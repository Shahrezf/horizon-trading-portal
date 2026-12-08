package com.group6.horizon.trade;

import com.group6.horizon.audit.AuditEvent;
import com.group6.horizon.audit.AuditLogService;
import com.group6.horizon.common.ApiException;
import com.group6.horizon.common.ErrorCode;
import com.group6.horizon.market.Decimals;
import com.group6.horizon.market.Fx;
import com.group6.horizon.market.MarketService;
import com.group6.horizon.market.TradeQuote;
import com.group6.horizon.trade.dto.ConversionPreview;
import com.group6.horizon.trade.dto.ConversionReceipt;
import com.group6.horizon.trade.dto.ConversionRequest;
import com.group6.horizon.wallet.Ledger;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.EnumSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Coin-to-coin conversion (F8, FR-06 to FR-08; design agreed Dec 7, plan item 5). A conversion
 * sells coin A and buys coin B in one transaction at one price snapshot, with a 0.5% fee.
 *
 * <p>Lock order, as for trades: the user's row first, then both holding rows in alphabetical order
 * of symbol, so concurrent conversions in opposite directions can't deadlock. Cash doesn't change:
 * the SELL leg's ledger entry (+proceeds) and the BUY leg's (-proceeds) cancel out, and the fee
 * comes out of what B is bought with. B's average cost is the full proceeds, fee included.
 *
 * <p>The conversion holds the client's Idempotency-Key: the same key and body replay the original
 * receipt, the same key with another body is refused (409).
 */
@Service
public class ConversionService {

  /** The simulated conversion fee: 0.5% of the proceeds, shown on the review and receipt. */
  static final BigDecimal FEE_RATE = new BigDecimal("0.005");

  private static final BigDecimal MIN_FEE = new BigDecimal("0.01");
  private static final int QUANTITY_SCALE = 8;
  private static final MathContext RATE_PRECISION = new MathContext(10, RoundingMode.DOWN);

  private static final Set<ErrorCode> AUDITED_REJECTIONS =
      EnumSet.of(ErrorCode.INSUFFICIENT_HOLDINGS, ErrorCode.PRICE_STALE);

  /** The result of POST /trades/convert. {@code created} is false for a replayed key. */
  public record ConversionResult(ConversionReceipt receipt, boolean created) {}

  /** A priced conversion. */
  public record Quote(
      String fromSymbol,
      String toSymbol,
      BigDecimal fromQuantity,
      BigDecimal toQuantity,
      BigDecimal fromPrice,
      BigDecimal toPrice,
      BigDecimal proceeds,
      BigDecimal fee,
      String priceSource,
      Instant priceAsOf) {}

  private final ConversionRepository conversions;
  private final TradeRepository trades;
  private final HoldingRepository holdings;
  private final Ledger ledger;
  private final MarketService market;
  private final AuditLogService audit;
  private final TransactionTemplate transaction;

  public ConversionService(
      ConversionRepository conversions,
      TradeRepository trades,
      HoldingRepository holdings,
      Ledger ledger,
      MarketService market,
      AuditLogService audit,
      PlatformTransactionManager transactions) {
    this.conversions = conversions;
    this.trades = trades;
    this.holdings = holdings;
    this.ledger = ledger;
    this.market = market;
    this.audit = audit;
    this.transaction = new TransactionTemplate(transactions);
  }

  /** The conversion review: what it would do now. Nothing is saved. */
  public ConversionPreview preview(UUID userId, ConversionRequest request) {
    validate(request);
    BigDecimal fx = fxRate(request);
    Quote quote = price(inUsd(request, fx), freshQuotes(request));
    BigDecimal heldFrom = held(userId, quote.fromSymbol());
    BigDecimal heldTo = held(userId, quote.toSymbol());
    checkHeld(quote, heldFrom);
    return new ConversionPreview(
        quote.fromSymbol(),
        quote.toSymbol(),
        quantity(quote.fromQuantity()),
        quantity(quote.toQuantity()),
        Decimals.price(quote.fromPrice()),
        Decimals.price(quote.toPrice()),
        rate(quote.fromPrice(), quote.toPrice()),
        Decimals.money(quote.proceeds()),
        feePercent(),
        Decimals.money(quote.fee()),
        quantity(heldFrom.subtract(quote.fromQuantity())),
        quantity(heldTo.add(quote.toQuantity())),
        quote.priceAsOf(),
        Fx.rate(fx));
  }

  /** Executes a conversion. 201 when new, 200 when the key is replayed. */
  public ConversionResult execute(
      UUID userId, UUID idempotencyKey, ConversionRequest request, String clientIp) {
    validate(request);
    String hash = requestHash(request);
    Optional<Conversion> existing =
        conversions.findByUserIdAndIdempotencyKey(userId, idempotencyKey);
    if (existing.isPresent()) {
      return replay(existing.get(), hash);
    }

    ConversionResult result;
    try {
      BigDecimal fx = fxRate(request);
      Quote quote = price(inUsd(request, fx), freshQuotes(request));
      result = transaction.execute(tx -> executeLocked(userId, idempotencyKey, hash, quote, fx));
    } catch (ApiException e) {
      if (AUDITED_REJECTIONS.contains(e.getCode())) {
        rejected(userId, request, e, clientIp);
      }
      throw e;
    }

    if (result.created()) {
      ConversionReceipt r = result.receipt();
      Map<String, Object> detail = new LinkedHashMap<>();
      detail.put("conversionId", r.id());
      detail.put("from", r.fromSymbol());
      detail.put("to", r.toSymbol());
      detail.put("fromQuantity", r.fromQuantity());
      detail.put("toQuantity", r.toQuantity());
      detail.put("proceeds", r.proceeds());
      detail.put("fee", r.fee());
      audit.record(AuditEvent.CONVERSION_EXECUTED, userId, detail, clientIp);
    }
    return result;
  }

  public ConversionReceipt get(UUID userId, UUID conversionId) {
    return conversions
        .findByIdAndUserId(conversionId, userId)
        .map(this::receipt)
        .orElseThrow(
            () ->
                new ApiException(
                    HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "That conversion was not found."));
  }

  private ConversionResult executeLocked(
      UUID userId, UUID idempotencyKey, String hash, Quote quote, BigDecimal fx) {
    trades
        .lockUser(userId)
        .orElseThrow(
            () ->
                new ApiException(
                    HttpStatus.UNAUTHORIZED, ErrorCode.UNAUTHENTICATED, "Please sign in again."));

    // The same key may have been used while this request waited for the lock
    Optional<Conversion> raced = conversions.findByUserIdAndIdempotencyKey(userId, idempotencyKey);
    if (raced.isPresent()) {
      return replay(raced.get(), hash);
    }

    // Both holding rows, locked in alphabetical order of symbol
    Holding from = null;
    Holding to = null;
    for (String symbol : List.of(quote.fromSymbol(), quote.toSymbol()).stream().sorted().toList()) {
      Holding h = holdings.lockByUserIdAndSymbol(userId, symbol).orElse(null);
      if (symbol.equals(quote.fromSymbol())) {
        from = h;
      } else {
        to = h;
      }
    }
    BigDecimal heldFrom = from == null ? BigDecimal.ZERO : from.getQuantity();
    BigDecimal heldTo = to == null ? BigDecimal.ZERO : to.getQuantity();
    checkHeld(quote, heldFrom);

    BigDecimal fromAfter = heldFrom.subtract(quote.fromQuantity());
    BigDecimal toAfter = heldTo.add(quote.toQuantity());
    BigDecimal cash = ledger.cash(userId);

    Conversion entered = new Conversion(userId, idempotencyKey, hash, quote, fromAfter, toAfter);
    entered.enteredInCad(fx);
    Conversion conversion = conversions.saveAndFlush(entered);
    Trade sell =
        trades.save(
            Trade.conversionLeg(
                userId,
                conversion.getId(),
                fill(quote.fromSymbol(), Side.SELL, quote.fromQuantity(), quote.fromPrice(), quote),
                BigDecimal.ZERO,
                cash,
                fromAfter));
    Trade buy =
        trades.saveAndFlush(
            Trade.conversionLeg(
                userId,
                conversion.getId(),
                fill(quote.toSymbol(), Side.BUY, quote.toQuantity(), quote.toPrice(), quote),
                quote.fee(),
                cash,
                toAfter));
    ledger.recordTrade(userId, sell.getId(), false, quote.proceeds());
    ledger.recordTrade(userId, buy.getId(), true, quote.proceeds());

    if (fromAfter.signum() == 0) {
      holdings.delete(from);
    } else {
      from.sold(quote.fromQuantity());
      holdings.save(from);
    }
    if (to == null) {
      to = new Holding(userId, quote.toSymbol());
    }
    to.bought(quote.toQuantity(), quote.proceeds());
    holdings.save(to);
    trades.flush();
    return new ConversionResult(receipt(conversion, sell.getId(), buy.getId()), true);
  }

  private ConversionResult replay(Conversion conversion, String hash) {
    if (!conversion.getRequestHash().equals(hash)) {
      throw new ApiException(
          HttpStatus.CONFLICT,
          ErrorCode.IDEMPOTENCY_KEY_REUSED,
          "This order key was already used for a different order.");
    }
    return new ConversionResult(receipt(conversion), false);
  }

  private List<TradeQuote> freshQuotes(ConversionRequest request) {
    List<TradeQuote> quotes = market.tradeQuotes(request.fromSymbol(), request.toSymbol());
    for (TradeQuote q : quotes) {
      if (q.freshness().stale() || q.price().signum() <= 0) {
        throw new ApiException(
            HttpStatus.CONFLICT,
            ErrorCode.PRICE_STALE,
            "Prices are out of date, so trading is paused until they refresh.");
      }
    }
    return quotes;
  }

  /**
   * Prices a conversion at one snapshot. The From quantity is as given, or what {@code amount}
   * worth of the coin is, rounded down to 8 places. Proceeds are rounded down to the cent, the fee
   * up (at least $0.01), and the To quantity down to 8 places, so a fraction of a cent or coin is
   * never created.
   */
  public static Quote price(ConversionRequest request, List<TradeQuote> quotes) {
    TradeQuote a = quotes.get(0);
    TradeQuote b = quotes.get(1);
    boolean byAmount = request.amount() != null;
    String field = byAmount ? "amount" : "quantity";
    BigDecimal fromQuantity =
        byAmount
            ? request.amount().divide(a.price(), QUANTITY_SCALE, RoundingMode.DOWN)
            : request.quantity().setScale(QUANTITY_SCALE, RoundingMode.UNNECESSARY);
    BigDecimal proceeds = fromQuantity.multiply(a.price()).setScale(2, RoundingMode.FLOOR);
    BigDecimal fee = proceeds.multiply(FEE_RATE).setScale(2, RoundingMode.CEILING).max(MIN_FEE);
    BigDecimal net = proceeds.subtract(fee);
    BigDecimal toQuantity =
        net.signum() > 0
            ? net.divide(b.price(), QUANTITY_SCALE, RoundingMode.DOWN)
            : BigDecimal.ZERO;
    if (net.compareTo(MIN_FEE) < 0 || toQuantity.signum() == 0) {
      throw ApiException.invalidField(
          field, "This is too small to convert. Conversions must be worth at least $0.02.");
    }
    return new Quote(
        a.asset().name(),
        b.asset().name(),
        fromQuantity,
        toQuantity,
        a.price(),
        b.price(),
        proceeds,
        fee,
        a.freshness().source(),
        a.freshness().asOf());
  }

  private static TradeService.Fill fill(
      String symbol, Side side, BigDecimal quantity, BigDecimal price, Quote quote) {
    return new TradeService.Fill(
        symbol, side, quantity, price, quote.proceeds(), quote.priceSource(), quote.priceAsOf());
  }

  private BigDecimal held(UUID userId, String symbol) {
    return holdings
        .findByUserIdAndSymbol(userId, symbol)
        .map(Holding::getQuantity)
        .orElse(BigDecimal.ZERO);
  }

  private static void checkHeld(Quote quote, BigDecimal held) {
    if (quote.fromQuantity().compareTo(held) > 0) {
      throw new ApiException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          ErrorCode.INSUFFICIENT_HOLDINGS,
          "You don't hold enough " + quote.fromSymbol() + " for this conversion.");
    }
  }

  private static void validate(ConversionRequest request) {
    if (request.quantity() == null && request.amount() == null) {
      throw ApiException.invalidField("quantity", "Enter a quantity or an amount.");
    }
    if (request.quantity() != null && request.amount() != null) {
      throw ApiException.invalidField("amount", "Enter a quantity or an amount, not both.");
    }
    if (symbol(request.fromSymbol()).equals(symbol(request.toSymbol()))) {
      throw ApiException.invalidField("toSymbol", "Choose two different coins.");
    }
  }

  /** The USD to CAD rate for a conversion entered in CAD (G9), or null for USD. */
  private BigDecimal fxRate(ConversionRequest request) {
    return request.enteredInCad() ? market.tradeUsdToCad() : null;
  }

  /** The conversion with a CAD amount converted to USD; unchanged otherwise (G9). */
  static ConversionRequest inUsd(ConversionRequest request, BigDecimal fx) {
    if (fx == null || request.amount() == null) {
      return request;
    }
    return request.withUsdAmount(Fx.toUsd(request.amount(), fx));
  }

  private void rejected(UUID userId, ConversionRequest request, ApiException e, String clientIp) {
    Map<String, Object> detail = new LinkedHashMap<>();
    detail.put("from", symbol(request.fromSymbol()));
    detail.put("to", symbol(request.toSymbol()));
    detail.put("code", e.getCode().name());
    audit.record(AuditEvent.CONVERSION_REJECTED, userId, detail, clientIp);
  }

  /** Same conversion → same hash: SOL and sol, 0.5 and 0.50000000 are the same. */
  public static String requestHash(ConversionRequest request) {
    String canonical =
        "CONVERT|"
            + symbol(request.fromSymbol())
            + "|"
            + symbol(request.toSymbol())
            + "|"
            + plain(request.quantity())
            + "|"
            + plain(request.amount())
            + (request.enteredInCad() ? "|CAD" : "");
    try {
      byte[] digest =
          MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(digest);
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  private ConversionReceipt receipt(Conversion c) {
    List<Trade> legs = trades.findByConversionIdOrderBySideDesc(c.getId());
    UUID sellId = null;
    UUID buyId = null;
    for (Trade t : legs) {
      if (t.getSide() == Side.SELL) {
        sellId = t.getId();
      } else {
        buyId = t.getId();
      }
    }
    return receipt(c, sellId, buyId);
  }

  private static ConversionReceipt receipt(Conversion c, UUID sellId, UUID buyId) {
    return new ConversionReceipt(
        c.getId(),
        c.getFromSymbol(),
        c.getToSymbol(),
        quantity(c.getFromQuantity()),
        quantity(c.getToQuantity()),
        Decimals.price(c.getFromPrice()),
        Decimals.price(c.getToPrice()),
        rate(c.getFromPrice(), c.getToPrice()),
        Decimals.money(c.getProceeds()),
        feePercent(),
        Decimals.money(c.getFee()),
        quantity(c.getFromHoldingAfter()),
        quantity(c.getToHoldingAfter()),
        sellId,
        buyId,
        c.getExecutedAt(),
        Fx.rate(c.getFxRate()));
  }

  /** One From coin in To coins, before the fee, to 10 significant digits. Display only. */
  static String rate(BigDecimal fromPrice, BigDecimal toPrice) {
    return fromPrice.divide(toPrice, RATE_PRECISION).stripTrailingZeros().toPlainString();
  }

  private static String feePercent() {
    return FEE_RATE.movePointRight(2).setScale(2, RoundingMode.UNNECESSARY).toPlainString();
  }

  private static String symbol(String s) {
    return s == null ? "" : s.trim().toUpperCase(Locale.ROOT);
  }

  private static String plain(BigDecimal value) {
    return value == null ? "" : value.stripTrailingZeros().toPlainString();
  }

  private static String quantity(BigDecimal value) {
    return value.setScale(QUANTITY_SCALE, RoundingMode.UNNECESSARY).toPlainString();
  }
}
