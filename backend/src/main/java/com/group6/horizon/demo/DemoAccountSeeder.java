package com.group6.horizon.demo;

import com.group6.horizon.demo.DemoPlan.Buy;
import com.group6.horizon.demo.DemoPlan.Convert;
import com.group6.horizon.demo.DemoPlan.Deposit;
import com.group6.horizon.demo.DemoPlan.Sell;
import com.group6.horizon.demo.DemoPlan.Step;
import com.group6.horizon.market.MarketService;
import com.group6.horizon.market.TrackedAsset;
import com.group6.horizon.market.TradeQuote;
import com.group6.horizon.market.dto.Freshness;
import com.group6.horizon.trade.ConversionService;
import com.group6.horizon.trade.Side;
import com.group6.horizon.trade.TradeService;
import com.group6.horizon.trade.dto.ConversionRequest;
import com.group6.horizon.trade.dto.TradeRequest;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.EnumMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Creates the demo account for presentations (off by default; {@code DEMO_SEED_ENABLED=true}).
 *
 * <p>The account gets a verified email, a linked sandbox bank (no Unit account behind it, so no
 * provider is called), and the 30 days of {@link DemoPlan} activity: deposits, buys, sells and
 * conversions, each backdated and priced at that coin's CoinGecko close at the time. Amounts use
 * the same rounding as live trades ({@link TradeService#price}, {@link ConversionService#price}),
 * and the rows are the same ones a live trade writes: trades, ledger entries, conversions and
 * holdings. Portfolio history, P&L and the receipts then work as for any user.
 *
 * <p>Runs once at startup in one transaction when enabled. An existing account with the demo email
 * is left alone unless {@code DEMO_RESET=true}, which deletes and rebuilds that one account. An
 * admin can also rebuild it from the admin page ({@link #rebuild}, FR-12) whenever DEMO_EMAIL and
 * DEMO_PASSWORD are set, even with startup seeding off.
 */
@Component
@Order(10)
@EnableConfigurationProperties(DemoAccountProperties.class)
public class DemoAccountSeeder implements ApplicationRunner {

  private static final Logger log = LoggerFactory.getLogger(DemoAccountSeeder.class);
  private static final int HISTORY_DAYS = 30;
  private static final String PRICE_SOURCE = "history";
  private static final List<String> WATCHLIST = List.of("BTC", "ETH", "SOL", "DOGE");

  /** What a seeding run did, for the log and tests. */
  public record Result(UUID userId, int trades, int conversions, int skipped, BigDecimal cash) {}

  private final DemoAccountProperties props;
  private final JdbcTemplate jdbc;
  private final PasswordEncoder passwords;
  private final MarketService market;
  private final Clock clock;
  private final TransactionTemplate transaction;

  public DemoAccountSeeder(
      DemoAccountProperties props,
      JdbcTemplate jdbc,
      PasswordEncoder passwords,
      MarketService market,
      Clock clock,
      PlatformTransactionManager transactions) {
    this.props = props;
    this.jdbc = jdbc;
    this.passwords = passwords;
    this.market = market;
    this.clock = clock;
    this.transaction = new TransactionTemplate(transactions);
  }

  @Override
  public void run(ApplicationArguments args) {
    if (!props.enabled()) {
      return;
    }
    try {
      seed()
          .ifPresent(
              r ->
                  log.info(
                      "Demo account ready: {} trades, {} conversions, cash ${} ({} steps skipped)",
                      r.trades(),
                      r.conversions(),
                      r.cash(),
                      r.skipped()));
    } catch (RuntimeException e) {
      // Never stop the app over the demo account
      log.error("Could not create the demo account", e);
    }
  }

  /** The demo account's email, normalised; empty when DEMO_EMAIL is not set. */
  public Optional<String> email() {
    String email = props.email() == null ? "" : props.email().trim().toLowerCase(Locale.ROOT);
    return email.contains("@") ? Optional.of(email) : Optional.empty();
  }

  /** DEMO_EMAIL and a valid DEMO_PASSWORD are set, so the account can be built. */
  public boolean configured() {
    String password = props.password() == null ? "" : props.password();
    return email().isPresent() && password.length() >= 8 && password.length() <= 128;
  }

  /**
   * Deletes the demo account (its trades, holdings, sessions and the rest cascade) and builds it
   * again with history ending today. The admin reset (FR-12).
   *
   * @throws IllegalStateException when the demo account is not configured
   */
  public Result rebuild() {
    return create(true)
        .orElseThrow(() -> new IllegalStateException("Demo account is not configured"));
  }

  /** Creates the demo account if needed. Empty when it was left as it was. */
  public Optional<Result> seed() {
    return create(props.reset());
  }

  private Optional<Result> create(boolean reset) {
    String email = props.email() == null ? "" : props.email().trim().toLowerCase(Locale.ROOT);
    String password = props.password() == null ? "" : props.password();
    if (!email.contains("@") || password.length() < 8 || password.length() > 128) {
      log.warn("Demo account not created: set DEMO_EMAIL and an 8 to 128 character DEMO_PASSWORD");
      return Optional.empty();
    }
    List<UUID> existing =
        jdbc.queryForList("SELECT id FROM users WHERE email = ?", UUID.class, email);
    if (!existing.isEmpty() && !reset) {
      log.info("Demo account already exists; set DEMO_RESET=true to rebuild it");
      return Optional.empty();
    }
    // Hash outside the transaction: BCrypt is slow on purpose
    String hash = passwords.encode(password);
    Prices prices = new Prices();
    return Optional.ofNullable(
        transaction.execute(
            tx -> {
              existing.forEach(id -> jdbc.update("DELETE FROM users WHERE id = ?", id));
              return build(email, hash, prices);
            }));
  }

  private Result build(String email, String passwordHash, Prices prices) {
    LocalDate today = LocalDate.ofInstant(clock.instant(), ZoneOffset.UTC);
    Instant opened = at(today, HISTORY_DAYS - 1, 12);
    UUID userId =
        jdbc.queryForObject(
            "INSERT INTO users (email, password_hash, display_name, email_verified_at, created_at,"
                + " updated_at) VALUES (?, ?, ?, ?, ?, ?) RETURNING id",
            UUID.class,
            email,
            passwordHash,
            props.displayName(),
            ts(opened),
            ts(opened),
            ts(opened));
    UUID bankId =
        jdbc.queryForObject(
            "INSERT INTO bank_accounts (user_id, account_mask, status, created_at, updated_at)"
                + " VALUES (?, '0000', 'ACTIVE', ?, ?) RETURNING id",
            UUID.class,
            userId,
            ts(opened),
            ts(opened));

    Account account = new Account(userId);
    int skipped = 0;
    for (Step step : DemoPlan.STEPS) {
      Instant when = at(today, step.daysAgo(), step.hour());
      boolean done =
          switch (step) {
            case Deposit d -> deposit(account, bankId, d.amount(), when);
            case Buy b -> buy(account, b, when, prices);
            case Sell s -> sell(account, s, when, prices);
            case Convert c -> convert(account, c, when, prices);
          };
      if (!done) {
        skipped++;
      }
    }

    account.holdings.forEach(
        (symbol, pos) ->
            jdbc.update(
                "INSERT INTO holdings (user_id, symbol, quantity, average_cost) VALUES (?, ?, ?, ?)",
                userId,
                symbol,
                pos.quantity,
                pos.averageCost));
    // A few coins on the dashboard's Watchlist card (FR-09)
    for (String symbol : WATCHLIST) {
      jdbc.update(
          "INSERT INTO watchlist_items (user_id, symbol, created_at) VALUES (?, ?, ?)",
          userId,
          symbol,
          ts(opened));
    }
    return new Result(userId, account.trades, account.conversions, skipped, account.cash);
  }

  // ---------------------------------------------------------------- steps

  private boolean deposit(Account a, UUID bankId, BigDecimal amount, Instant when) {
    a.cash = a.cash.add(amount);
    UUID depositId =
        jdbc.queryForObject(
            "INSERT INTO deposits (user_id, bank_account_id, amount, idempotency_key, request_hash,"
                + " status, settlement, cash_balance_after, created_at, updated_at)"
                + " VALUES (?, ?, ?, ?, ?, 'COMPLETED', 'SETTLED', ?, ?, ?) RETURNING id",
            UUID.class,
            a.userId,
            bankId,
            amount,
            UUID.randomUUID(),
            randomHash(),
            a.cash,
            ts(when),
            ts(when));
    jdbc.update(
        "INSERT INTO ledger_entries (user_id, kind, amount, deposit_id, created_at)"
            + " VALUES (?, 'DEPOSIT', ?, ?, ?)",
        a.userId,
        amount,
        depositId,
        ts(when));
    return true;
  }

  private boolean buy(Account a, Buy b, Instant when, Prices prices) {
    TradeRequest request = new TradeRequest(b.symbol(), Side.BUY, null, b.usd());
    TradeService.Fill fill = TradeService.price(request, prices.quote(b.symbol(), when));
    if (fill.total().compareTo(a.cash) > 0) {
      return false;
    }
    a.cash = a.cash.subtract(fill.total());
    BigDecimal after = a.bought(fill.symbol(), fill.quantity(), fill.total());
    UUID tradeId = insertTrade(a, fill, after, when, TradeService.requestHash(request), null, null);
    ledgerForTrade(a.userId, tradeId, true, fill.total(), when);
    a.trades++;
    return true;
  }

  private boolean sell(Account a, Sell s, Instant when, Prices prices) {
    BigDecimal quantity = a.share(s.symbol(), s.share());
    if (quantity.signum() == 0) {
      return false;
    }
    TradeRequest request = new TradeRequest(s.symbol(), Side.SELL, quantity, null);
    TradeService.Fill fill = TradeService.price(request, prices.quote(s.symbol(), when));
    a.cash = a.cash.add(fill.total());
    BigDecimal after = a.sold(fill.symbol(), fill.quantity());
    UUID tradeId = insertTrade(a, fill, after, when, TradeService.requestHash(request), null, null);
    ledgerForTrade(a.userId, tradeId, false, fill.total(), when);
    a.trades++;
    return true;
  }

  private boolean convert(Account a, Convert c, Instant when, Prices prices) {
    BigDecimal quantity = a.share(c.from(), c.share());
    if (quantity.signum() == 0) {
      return false;
    }
    ConversionRequest request = new ConversionRequest(c.from(), c.to(), quantity, null);
    ConversionService.Quote q =
        ConversionService.price(
            request, List.of(prices.quote(c.from(), when), prices.quote(c.to(), when)));
    BigDecimal fromAfter = a.sold(q.fromSymbol(), q.fromQuantity());
    BigDecimal toAfter = a.bought(q.toSymbol(), q.toQuantity(), q.proceeds());
    UUID conversionId =
        jdbc.queryForObject(
            "INSERT INTO conversions (user_id, from_symbol, to_symbol, from_quantity, to_quantity,"
                + " from_price, to_price, proceeds, fee, from_holding_after, to_holding_after,"
                + " price_source, price_as_of, idempotency_key, request_hash, executed_at)"
                + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id",
            UUID.class,
            a.userId,
            q.fromSymbol(),
            q.toSymbol(),
            q.fromQuantity(),
            q.toQuantity(),
            q.fromPrice(),
            q.toPrice(),
            q.proceeds(),
            q.fee(),
            fromAfter,
            toAfter,
            PRICE_SOURCE,
            ts(when),
            UUID.randomUUID(),
            ConversionService.requestHash(request),
            ts(when));
    TradeService.Fill sell =
        new TradeService.Fill(
            q.fromSymbol(),
            Side.SELL,
            q.fromQuantity(),
            q.fromPrice(),
            q.proceeds(),
            PRICE_SOURCE,
            when);
    TradeService.Fill buy =
        new TradeService.Fill(
            q.toSymbol(), Side.BUY, q.toQuantity(), q.toPrice(), q.proceeds(), PRICE_SOURCE, when);
    UUID sellId = insertTrade(a, sell, fromAfter, when, null, conversionId, BigDecimal.ZERO);
    UUID buyId = insertTrade(a, buy, toAfter, when.plusSeconds(1), null, conversionId, q.fee());
    ledgerForTrade(a.userId, sellId, false, q.proceeds(), when);
    ledgerForTrade(a.userId, buyId, true, q.proceeds(), when.plusSeconds(1));
    a.conversions++;
    return true;
  }

  // ---------------------------------------------------------------- rows

  private UUID insertTrade(
      Account a,
      TradeService.Fill fill,
      BigDecimal holdingAfter,
      Instant when,
      String requestHash,
      UUID conversionId,
      BigDecimal fee) {
    boolean ownKey = conversionId == null;
    return jdbc.queryForObject(
        "INSERT INTO trades (user_id, symbol, side, quantity, price, total, cash_after,"
            + " holding_after, price_source, price_as_of, idempotency_key, request_hash,"
            + " executed_at, conversion_id, fee)"
            + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id",
        UUID.class,
        a.userId,
        fill.symbol(),
        fill.side().name(),
        fill.quantity(),
        fill.price(),
        fill.total(),
        a.cash,
        holdingAfter,
        PRICE_SOURCE,
        ts(when),
        ownKey ? UUID.randomUUID() : null,
        ownKey ? requestHash : null,
        ts(when),
        conversionId,
        fee == null ? BigDecimal.ZERO : fee);
  }

  private void ledgerForTrade(
      UUID userId, UUID tradeId, boolean buy, BigDecimal total, Instant when) {
    jdbc.update(
        "INSERT INTO ledger_entries (user_id, kind, amount, trade_id, created_at)"
            + " VALUES (?, ?, ?, ?, ?)",
        userId,
        buy ? "TRADE_BUY" : "TRADE_SELL",
        buy ? total.negate() : total,
        tradeId,
        ts(when));
  }

  // ---------------------------------------------------------------- helpers

  private static Instant at(LocalDate today, int daysAgo, int hour) {
    return today
        .minusDays(daysAgo)
        .atStartOfDay(ZoneOffset.UTC)
        .toInstant()
        .plus(hour, ChronoUnit.HOURS);
  }

  private static Timestamp ts(Instant instant) {
    return Timestamp.from(instant);
  }

  private static String randomHash() {
    byte[] bytes = new byte[32];
    new java.security.SecureRandom().nextBytes(bytes);
    return HexFormat.of().formatHex(bytes);
  }

  /** The account as the plan runs: cash and positions with their average cost. */
  private static final class Account {
    final UUID userId;
    final Map<String, Position> holdings = new TreeMap<>();
    BigDecimal cash = BigDecimal.ZERO;
    int trades;
    int conversions;

    Account(UUID userId) {
      this.userId = userId;
    }

    /** {@code share} of the holding, rounded down to 8 places; all of it at 1. */
    BigDecimal share(String symbol, BigDecimal share) {
      Position p = holdings.get(symbol);
      if (p == null) {
        return BigDecimal.ZERO;
      }
      return share.compareTo(BigDecimal.ONE) >= 0
          ? p.quantity
          : p.quantity.multiply(share).setScale(8, RoundingMode.DOWN);
    }

    /** Same average-cost rule as {@code Holding.bought}. Returns the quantity after. */
    BigDecimal bought(String symbol, BigDecimal coins, BigDecimal cost) {
      Position p = holdings.computeIfAbsent(symbol, s -> new Position());
      BigDecimal quantity = p.quantity.add(coins);
      p.averageCost =
          p.quantity.multiply(p.averageCost).add(cost).divide(quantity, 8, RoundingMode.HALF_UP);
      p.quantity = quantity;
      return quantity;
    }

    BigDecimal sold(String symbol, BigDecimal coins) {
      Position p = holdings.get(symbol);
      p.quantity = p.quantity.subtract(coins);
      if (p.quantity.signum() == 0) {
        holdings.remove(symbol);
        return BigDecimal.ZERO;
      }
      return p.quantity;
    }
  }

  private static final class Position {
    BigDecimal quantity = BigDecimal.ZERO;
    BigDecimal averageCost = BigDecimal.ZERO;
  }

  /** Each coin's close at a moment, from the same 30-day candles the history chart uses. */
  private final class Prices {
    private final Map<TrackedAsset, NavigableMap<Instant, BigDecimal>> closes =
        new EnumMap<>(TrackedAsset.class);

    TradeQuote quote(String symbol, Instant when) {
      TrackedAsset asset = TrackedAsset.fromSymbol(symbol).orElseThrow();
      NavigableMap<Instant, BigDecimal> series =
          closes.computeIfAbsent(asset, a -> market.closes(a, HISTORY_DAYS));
      Map.Entry<Instant, BigDecimal> close = series.floorEntry(when);
      if (close == null) {
        close = series.firstEntry();
      }
      BigDecimal price = close != null ? close.getValue() : market.tradeQuote(symbol).price();
      return new TradeQuote(asset, price, new Freshness(false, PRICE_SOURCE, when));
    }
  }
}
