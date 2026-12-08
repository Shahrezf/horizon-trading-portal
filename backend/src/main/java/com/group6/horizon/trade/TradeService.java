package com.group6.horizon.trade;

import com.group6.horizon.audit.AuditEvent;
import com.group6.horizon.audit.AuditLogService;
import com.group6.horizon.common.ApiException;
import com.group6.horizon.common.ErrorCode;
import com.group6.horizon.market.Decimals;
import com.group6.horizon.market.Fx;
import com.group6.horizon.market.MarketService;
import com.group6.horizon.market.TradeQuote;
import com.group6.horizon.trade.dto.TradePage;
import com.group6.horizon.trade.dto.TradePreview;
import com.group6.horizon.trade.dto.TradeReceipt;
import com.group6.horizon.trade.dto.TradeRequest;
import com.group6.horizon.trade.dto.TradeSummary;
import com.group6.horizon.wallet.Ledger;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.EnumSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The trade engine (FR-06 to FR-08, T13). Trades fill against Horizon's own ledger at the backend's
 * market price, never a client price and never as an Alpaca order (decided Dec 7).
 *
 * <p>A trade runs in one database transaction (TC029): lock the user's row, then the holding row
 * (TC024); check cash or coins; write the trade, its ledger entry and the holding. Any failure
 * rolls all of it back. The user's row lock makes one user's orders run one at a time, so two
 * orders sent together can never spend the same cash or sell the same coins.
 *
 * <p>The client's Idempotency-Key is the trade's identity (TC025): the same key and body return the
 * original receipt (200), the same key with another body is refused (409). A replay is answered
 * before the price is checked, so a retry after prices go stale still gets its receipt.
 */
@Service
public class TradeService {

  private static final BigDecimal MIN_TOTAL = new BigDecimal("0.01");
  private static final int QUANTITY_SCALE = 8;
  private static final int MAX_PAGE_SIZE = 100;

  /** Refusals worth an audit row (T16); input mistakes and key reuse are not. */
  private static final Set<ErrorCode> AUDITED_REJECTIONS =
      EnumSet.of(
          ErrorCode.INSUFFICIENT_FUNDS, ErrorCode.INSUFFICIENT_HOLDINGS, ErrorCode.PRICE_STALE);

  /** The result of POST /trades. {@code created} is false for a replayed key. */
  public record TradeResult(TradeReceipt receipt, boolean created) {}

  /** A priced order: what would be bought or sold, at what price, for how much cash. */
  public record Fill(
      String symbol,
      Side side,
      BigDecimal quantity,
      BigDecimal price,
      BigDecimal total,
      String priceSource,
      Instant priceAsOf) {

    public boolean buy() {
      return side == Side.BUY;
    }
  }

  private final TradeRepository trades;
  private final HoldingRepository holdings;
  private final Ledger ledger;
  private final MarketService market;
  private final AuditLogService audit;
  private final TransactionTemplate transaction;

  public TradeService(
      TradeRepository trades,
      HoldingRepository holdings,
      Ledger ledger,
      MarketService market,
      AuditLogService audit,
      PlatformTransactionManager transactions) {
    this.trades = trades;
    this.holdings = holdings;
    this.ledger = ledger;
    this.market = market;
    this.audit = audit;
    this.transaction = new TransactionTemplate(transactions);
  }

  /** Order review (FR-07, TC013): what the trade would do now. Nothing is saved. */
  public TradePreview preview(UUID userId, TradeRequest request) {
    requireQuantityOrAmount(request);
    BigDecimal fx = fxRate(request);
    Fill fill = price(inUsd(request, fx), freshQuote(request.symbol()));
    BigDecimal cash = ledger.cash(userId);
    BigDecimal held =
        holdings
            .findByUserIdAndSymbol(userId, fill.symbol())
            .map(Holding::getQuantity)
            .orElse(BigDecimal.ZERO);
    checkAffordable(fill, cash, held);
    return new TradePreview(
        fill.symbol(),
        fill.side().name(),
        quantity(fill.quantity()),
        Decimals.price(fill.price()),
        Decimals.money(fill.total()),
        Decimals.money(cashAfter(fill, cash)),
        quantity(holdingAfter(fill, held)),
        fill.priceAsOf(),
        Fx.rate(fx));
  }

  /** Executes a trade (FR-06, FR-08). 201 when new, 200 when the key is replayed. */
  public TradeResult execute(
      UUID userId, UUID idempotencyKey, TradeRequest request, String clientIp) {
    requireQuantityOrAmount(request);
    String hash = requestHash(request);
    Optional<Trade> existing = trades.findByUserIdAndIdempotencyKey(userId, idempotencyKey);
    if (existing.isPresent()) {
      return replay(existing.get(), hash);
    }

    Fill fill;
    TradeResult result;
    try {
      BigDecimal fx = fxRate(request);
      fill = price(inUsd(request, fx), freshQuote(request.symbol()));
      result = transaction.execute(tx -> executeLocked(userId, idempotencyKey, hash, fill, fx));
    } catch (ApiException e) {
      if (AUDITED_REJECTIONS.contains(e.getCode())) {
        rejected(userId, request, e, clientIp);
      }
      throw e;
    }

    if (result.created()) {
      TradeReceipt r = result.receipt();
      Map<String, Object> detail = new LinkedHashMap<>();
      detail.put("tradeId", r.id());
      detail.put("symbol", r.symbol());
      detail.put("side", r.side());
      detail.put("quantity", r.quantity());
      detail.put("price", r.price());
      detail.put("total", r.total());
      audit.record(AuditEvent.TRADE_EXECUTED, userId, detail, clientIp);
    }
    return result;
  }

  public TradeReceipt get(UUID userId, UUID tradeId) {
    return trades
        .findByIdAndUserId(tradeId, userId)
        .map(TradeService::receipt)
        .orElseThrow(
            () ->
                new ApiException(
                    HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "That trade was not found."));
  }

  /** The user's trades, newest first. */
  public TradePage list(UUID userId, int page, int size) {
    if (page < 0) {
      throw ApiException.invalidField("page", "page must be 0 or more.");
    }
    if (size < 1 || size > MAX_PAGE_SIZE) {
      throw ApiException.invalidField("size", "size must be between 1 and 100.");
    }
    Page<Trade> result =
        trades.findByUserIdOrderByExecutedAtDescIdDesc(userId, PageRequest.of(page, size));
    return new TradePage(
        result.getContent().stream().map(TradeService::summary).toList(),
        page,
        size,
        result.getTotalElements());
  }

  private TradeResult executeLocked(
      UUID userId, UUID idempotencyKey, String hash, Fill fill, BigDecimal fx) {
    trades
        .lockUser(userId)
        .orElseThrow(
            () ->
                new ApiException(
                    HttpStatus.UNAUTHORIZED, ErrorCode.UNAUTHENTICATED, "Please sign in again."));

    // The same key may have been filled while this request waited for the lock
    Optional<Trade> raced = trades.findByUserIdAndIdempotencyKey(userId, idempotencyKey);
    if (raced.isPresent()) {
      return replay(raced.get(), hash);
    }

    BigDecimal cash = ledger.cash(userId);
    Holding holding = holdings.lockByUserIdAndSymbol(userId, fill.symbol()).orElse(null);
    BigDecimal held = holding == null ? BigDecimal.ZERO : holding.getQuantity();
    checkAffordable(fill, cash, held);

    BigDecimal holdingAfter = holdingAfter(fill, held);
    Trade entered =
        new Trade(userId, idempotencyKey, hash, fill, cashAfter(fill, cash), holdingAfter);
    entered.enteredInCad(fx);
    Trade trade = trades.saveAndFlush(entered);
    ledger.recordTrade(userId, trade.getId(), fill.buy(), fill.total());

    if (fill.buy()) {
      if (holding == null) {
        holding = new Holding(userId, fill.symbol());
      }
      holding.bought(fill.quantity(), fill.total());
      holdings.save(holding);
    } else if (holdingAfter.signum() == 0) {
      holdings.delete(holding);
    } else {
      holding.sold(fill.quantity());
      holdings.save(holding);
    }
    trades.flush();
    return new TradeResult(receipt(trade), true);
  }

  private static TradeResult replay(Trade trade, String hash) {
    if (!trade.getRequestHash().equals(hash)) {
      throw new ApiException(
          HttpStatus.CONFLICT,
          ErrorCode.IDEMPOTENCY_KEY_REUSED,
          "This order key was already used for a different order.");
    }
    return new TradeResult(receipt(trade), false);
  }

  /** The USD to CAD rate for an order entered in CAD (G9), or null for USD. */
  private BigDecimal fxRate(TradeRequest request) {
    return request.enteredInCad() ? market.tradeUsdToCad() : null;
  }

  /** The order with a CAD amount converted to USD; unchanged for USD or a quantity (G9). */
  static TradeRequest inUsd(TradeRequest request, BigDecimal fx) {
    if (fx == null || request.amount() == null) {
      return request;
    }
    return request.withUsdAmount(Fx.toUsd(request.amount(), fx));
  }

  private TradeQuote freshQuote(String symbol) {
    TradeQuote quote = market.tradeQuote(symbol);
    if (quote.freshness().stale() || quote.price().signum() <= 0) {
      throw new ApiException(
          HttpStatus.CONFLICT,
          ErrorCode.PRICE_STALE,
          "Prices are out of date, so trading is paused until they refresh.");
    }
    return quote;
  }

  /**
   * Prices an order. With {@code amount}, the quantity is what that much cash buys (or raises),
   * rounded down to 8 places. The total is rounded to the cent in Horizon's favour: up for a buy,
   * down for a sell, so a fraction of a cent is never created. Orders worth under a cent are
   * refused.
   */
  public static Fill price(TradeRequest request, TradeQuote quote) {
    BigDecimal price = quote.price();
    boolean byAmount = request.amount() != null;
    BigDecimal quantity =
        byAmount
            ? request.amount().divide(price, QUANTITY_SCALE, RoundingMode.DOWN)
            : request.quantity().setScale(QUANTITY_SCALE, RoundingMode.UNNECESSARY);
    RoundingMode toCents = request.side() == Side.BUY ? RoundingMode.CEILING : RoundingMode.FLOOR;
    BigDecimal value = quantity.multiply(price);
    if (value.compareTo(MIN_TOTAL) < 0) {
      throw ApiException.invalidField(
          byAmount ? "amount" : "quantity", "Orders must be worth at least $0.01.");
    }
    return new Fill(
        quote.asset().name(),
        request.side(),
        quantity,
        price,
        value.setScale(2, toCents),
        quote.freshness().source(),
        quote.freshness().asOf());
  }

  private static void checkAffordable(Fill fill, BigDecimal cash, BigDecimal held) {
    if (fill.buy() && fill.total().compareTo(cash) > 0) {
      throw new ApiException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          ErrorCode.INSUFFICIENT_FUNDS,
          "You don't have enough practice cash for this order.");
    }
    if (!fill.buy() && fill.quantity().compareTo(held) > 0) {
      throw new ApiException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          ErrorCode.INSUFFICIENT_HOLDINGS,
          "You don't hold enough " + fill.symbol() + " for this order.");
    }
  }

  private static BigDecimal cashAfter(Fill fill, BigDecimal cash) {
    return fill.buy() ? cash.subtract(fill.total()) : cash.add(fill.total());
  }

  private static BigDecimal holdingAfter(Fill fill, BigDecimal held) {
    return fill.buy() ? held.add(fill.quantity()) : held.subtract(fill.quantity());
  }

  private static void requireQuantityOrAmount(TradeRequest request) {
    if (request.quantity() == null && request.amount() == null) {
      throw ApiException.invalidField("quantity", "Enter a quantity or an amount.");
    }
    if (request.quantity() != null && request.amount() != null) {
      throw ApiException.invalidField("amount", "Enter a quantity or an amount, not both.");
    }
  }

  private void rejected(UUID userId, TradeRequest request, ApiException e, String clientIp) {
    Map<String, Object> detail = new LinkedHashMap<>();
    detail.put("symbol", request.symbol().trim().toUpperCase(Locale.ROOT));
    detail.put("side", request.side().name());
    detail.put("code", e.getCode().name());
    audit.record(AuditEvent.TRADE_REJECTED, userId, detail, clientIp);
  }

  /** Same order → same hash: BTC and btc, 0.5 and 0.50000000 are the same. */
  public static String requestHash(TradeRequest request) {
    String canonical =
        request.symbol().trim().toUpperCase(Locale.ROOT)
            + "|"
            + request.side()
            + "|"
            + plain(request.quantity())
            + "|"
            + plain(request.amount())
            // CAD orders hash differently; USD hashes are unchanged from before G9
            + (request.enteredInCad() ? "|CAD" : "");
    try {
      byte[] digest =
          MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(digest);
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  private static String plain(BigDecimal value) {
    return value == null ? "" : value.stripTrailingZeros().toPlainString();
  }

  private static String quantity(BigDecimal value) {
    return value.setScale(QUANTITY_SCALE, RoundingMode.UNNECESSARY).toPlainString();
  }

  private static TradeReceipt receipt(Trade t) {
    return new TradeReceipt(
        t.getId(),
        t.getSymbol(),
        t.getSide().name(),
        quantity(t.getQuantity()),
        Decimals.price(t.getPrice()),
        Decimals.money(t.getTotal()),
        Decimals.money(t.getCashAfter()),
        quantity(t.getHoldingAfter()),
        Decimals.money(t.getFee()),
        t.getConversionId(),
        t.getExecutedAt(),
        Fx.rate(t.getFxRate()));
  }

  private static TradeSummary summary(Trade t) {
    return new TradeSummary(
        t.getId(),
        t.getSymbol(),
        t.getSide().name(),
        quantity(t.getQuantity()),
        Decimals.price(t.getPrice()),
        Decimals.money(t.getTotal()),
        Decimals.money(t.getFee()),
        t.getConversionId(),
        t.getExecutedAt());
  }
}
