package com.group6.horizon.trade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.group6.horizon.TestAuthKey;
import com.group6.horizon.TestcontainersConfiguration;
import com.group6.horizon.audit.AuditEvent;
import com.group6.horizon.audit.AuditLogRepository;
import com.group6.horizon.auth.CookieService;
import com.group6.horizon.common.ApiException;
import com.group6.horizon.common.ErrorCode;
import com.group6.horizon.mail.RecordingEmailSender;
import com.group6.horizon.market.MarketService;
import com.group6.horizon.market.TrackedAsset;
import com.group6.horizon.market.TradeQuote;
import com.group6.horizon.market.dto.Freshness;
import com.group6.horizon.trade.dto.TradeRequest;
import com.group6.horizon.wallet.Ledger;
import jakarta.servlet.http.Cookie;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * The trade engine end to end against Postgres (FR-06 to FR-08; TC013 to TC016, TC024, TC025,
 * TC029). Prices come from a mocked {@link MarketService}, so every test knows the fill price; the
 * pricing itself is covered by {@code MarketServiceTest}.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, RecordingEmailSender.Config.class})
class TradeIntegrationTest {

  private static final Instant AS_OF = Instant.parse("2026-12-07T12:00:00Z");

  @Autowired private MockMvc mvc;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private AuditLogRepository auditLog;
  @Autowired private ObjectMapper json;
  @Autowired private TradeService tradeService;

  @MockitoBean private MarketService market;
  @MockitoSpyBean private Ledger ledger;

  private Cookie user;
  private UUID userId;

  @DynamicPropertySource
  static void authKey(DynamicPropertyRegistry registry) {
    TestAuthKey.register(registry);
  }

  @BeforeEach
  void setUp() throws Exception {
    jdbc.execute(
        "TRUNCATE holdings, trades, ledger_entries, deposits, bank_accounts, brokerage_accounts,"
            + " audit_log, refresh_sessions, users RESTART IDENTITY CASCADE");
    price("BTC", "50000.00", false);
    price("ETH", "2500.00", false);
    user = signUp("ada@example.com");
    userId =
        jdbc.queryForObject("SELECT id FROM users WHERE email = 'ada@example.com'", UUID.class);
    fund(userId, "10000.00");
  }

  @AfterEach
  void resetSpy() {
    Mockito.reset(ledger);
  }

  // ---------------------------------------------------------------- buy and sell

  @Test
  void buyFillsAtTheServerPriceAndMovesCashAndCoins() throws Exception {
    // TC014: a client price is ignored; the fill uses the market service's price
    trade(
            UUID.randomUUID(),
            """
        {"symbol": "btc", "side": "BUY", "quantity": "0.1", "price": "1.00"}
        """)
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.symbol").value("BTC"))
        .andExpect(jsonPath("$.side").value("BUY"))
        .andExpect(jsonPath("$.quantity").value("0.10000000"))
        .andExpect(jsonPath("$.price").value("50000.00"))
        .andExpect(jsonPath("$.total").value("5000.00"))
        .andExpect(jsonPath("$.cashAfter").value("5000.00"))
        .andExpect(jsonPath("$.holdingAfter").value("0.10000000"))
        .andExpect(jsonPath("$.executedAt").exists());

    assertThat(cash()).isEqualByComparingTo("5000.00");
    assertThat(held("BTC")).isEqualByComparingTo("0.1");
    assertThat(
            jdbc.queryForObject(
                "SELECT average_cost FROM holdings WHERE symbol = 'BTC'", BigDecimal.class))
        .isEqualByComparingTo("50000");
    assertThat(
            jdbc.queryForObject(
                "SELECT amount FROM ledger_entries WHERE kind = 'TRADE_BUY'", BigDecimal.class))
        .isEqualByComparingTo("-5000.00");
    assertThat(auditLog.findAll()).anyMatch(e -> e.getEventType() == AuditEvent.TRADE_EXECUTED);
  }

  @Test
  void buyByAmountRoundsTheQuantityDown() throws Exception {
    price("ETH", "3000.00", false);
    trade(
            UUID.randomUUID(),
            """
        {"symbol": "ETH", "side": "BUY", "amount": "100.00"}
        """)
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.quantity").value("0.03333333"))
        .andExpect(jsonPath("$.total").value("100.00"))
        .andExpect(jsonPath("$.cashAfter").value("9900.00"));
  }

  @Test
  void sellCreditsCashAndClosesThePosition() throws Exception {
    // TC016
    trade(UUID.randomUUID(), buy("BTC", "0.2")).andExpect(status().isCreated());
    price("BTC", "60000.00", false);

    trade(UUID.randomUUID(), sell("BTC", "0.05"))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.total").value("3000.00"))
        .andExpect(jsonPath("$.cashAfter").value("3000.00"))
        .andExpect(jsonPath("$.holdingAfter").value("0.15000000"));
    // A sell keeps the average buy price
    assertThat(
            jdbc.queryForObject(
                "SELECT average_cost FROM holdings WHERE symbol = 'BTC'", BigDecimal.class))
        .isEqualByComparingTo("50000");

    trade(UUID.randomUUID(), sell("BTC", "0.15"))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.holdingAfter").value("0.00000000"))
        .andExpect(jsonPath("$.cashAfter").value("12000.00"));
    assertThat(jdbc.queryForObject("SELECT count(*) FROM holdings", Integer.class)).isZero();
    assertThat(cash()).isEqualByComparingTo("12000.00");
  }

  @Test
  void previewShowsTheTradeWithoutSavingIt() throws Exception {
    // TC013
    mvc.perform(
            post("/api/v1/trades/preview")
                .with(csrf())
                .cookie(user)
                .contentType(MediaType.APPLICATION_JSON)
                .content(buy("BTC", "0.01")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.price").value("50000.00"))
        .andExpect(jsonPath("$.total").value("500.00"))
        .andExpect(jsonPath("$.cashAfter").value("9500.00"))
        .andExpect(jsonPath("$.holdingAfter").value("0.01000000"))
        .andExpect(jsonPath("$.priceAsOf").value("2026-12-07T12:00:00Z"));
    assertThat(jdbc.queryForObject("SELECT count(*) FROM trades", Integer.class)).isZero();
    assertThat(cash()).isEqualByComparingTo("10000.00");
  }

  // ---------------------------------------------------------------- refusals

  @Test
  void buyingMoreThanTheCashIsRefusedAndNothingIsRecorded() throws Exception {
    // TC015
    trade(UUID.randomUUID(), buy("BTC", "0.3"))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("INSUFFICIENT_FUNDS"));
    assertThat(jdbc.queryForObject("SELECT count(*) FROM trades", Integer.class)).isZero();
    assertThat(cash()).isEqualByComparingTo("10000.00");
    assertThat(auditLog.findAll()).anyMatch(e -> e.getEventType() == AuditEvent.TRADE_REJECTED);
  }

  @Test
  void sellingMoreThanIsHeldIsRefused() throws Exception {
    // TC015
    trade(UUID.randomUUID(), sell("ETH", "1"))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("INSUFFICIENT_HOLDINGS"));

    trade(UUID.randomUUID(), buy("ETH", "1")).andExpect(status().isCreated());
    trade(UUID.randomUUID(), sell("ETH", "1.00000001"))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("INSUFFICIENT_HOLDINGS"));
    assertThat(held("ETH")).isEqualByComparingTo("1");
  }

  @Test
  void stalePricesPauseTrading() throws Exception {
    // TC026
    price("BTC", "50000.00", true);
    trade(UUID.randomUUID(), buy("BTC", "0.01"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("PRICE_STALE"));
    assertThat(jdbc.queryForObject("SELECT count(*) FROM trades", Integer.class)).isZero();
  }

  @Test
  void badOrdersAreValidationErrors() throws Exception {
    trade(
            UUID.randomUUID(),
            """
        {"symbol": "BTC", "side": "BUY"}
        """)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.fieldErrors.quantity").exists());
    trade(
            UUID.randomUUID(),
            """
        {"symbol": "BTC", "side": "BUY", "quantity": "0.1", "amount": "10.00"}
        """)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.fieldErrors.amount").exists());
    trade(UUID.randomUUID(), buy("BTC", "-1"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.fieldErrors.quantity").exists());
    trade(UUID.randomUUID(), buy("BTC", "0.000000001"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.fieldErrors.quantity").exists());
    // Worth less than a cent
    trade(UUID.randomUUID(), buy("BTC", "0.00000001"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.fieldErrors.quantity").exists());
    mvc.perform(
            post("/api/v1/trades")
                .with(csrf())
                .cookie(user)
                .contentType(MediaType.APPLICATION_JSON)
                .content(buy("BTC", "0.1")))
        .andExpect(status().isBadRequest());
  }

  @Test
  void tradesNeedCsrfAndASession() throws Exception {
    mvc.perform(
            post("/api/v1/trades")
                .cookie(user)
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content(buy("BTC", "0.1")))
        .andExpect(status().isForbidden());
    mvc.perform(
            post("/api/v1/trades")
                .with(csrf())
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content(buy("BTC", "0.1")))
        .andExpect(status().isUnauthorized());
  }

  // ---------------------------------------------------------------- idempotency

  @Test
  void replayingAKeyReturnsTheOriginalReceiptWithoutASecondTrade() throws Exception {
    // TC025
    UUID key = UUID.randomUUID();
    String first =
        trade(key, buy("BTC", "0.1"))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();

    // Even after the price moves and goes stale, the replay is the original receipt
    price("BTC", "1.00", true);
    String second =
        trade(key, buy("btc", "0.10000000"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();

    assertThat(json.readTree(second)).isEqualTo(json.readTree(first));
    assertThat(jdbc.queryForObject("SELECT count(*) FROM trades", Integer.class)).isEqualTo(1);
    assertThat(cash()).isEqualByComparingTo("5000.00");
  }

  @Test
  void reusingAKeyForADifferentOrderIsAConflict() throws Exception {
    UUID key = UUID.randomUUID();
    trade(key, buy("BTC", "0.1")).andExpect(status().isCreated());
    trade(key, buy("BTC", "0.2"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REUSED"));
    assertThat(jdbc.queryForObject("SELECT count(*) FROM trades", Integer.class)).isEqualTo(1);
  }

  // ---------------------------------------------------------------- amounts in CAD (G9)

  @Test
  void anAmountInCadIsConvertedToUsdAndTheRateIsKept() throws Exception {
    price("ETH", "3000.00", false);
    when(market.tradeUsdToCad()).thenReturn(new BigDecimal("1.250000"));
    UUID key = UUID.randomUUID();
    String cad =
        """
        {"symbol": "ETH", "side": "BUY", "amount": "125.00", "currency": "CAD"}
        """;

    mvc.perform(
            post("/api/v1/trades/preview")
                .with(csrf())
                .cookie(user)
                .contentType(MediaType.APPLICATION_JSON)
                .content(cad))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.total").value("100.00"))
        .andExpect(jsonPath("$.fxRate").value("1.250000"));

    String first =
        trade(key, cad)
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.quantity").value("0.03333333"))
            .andExpect(jsonPath("$.total").value("100.00"))
            .andExpect(jsonPath("$.cashAfter").value("9900.00"))
            .andExpect(jsonPath("$.fxRate").value("1.250000"))
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(jdbc.queryForObject("SELECT fx_rate FROM trades", BigDecimal.class))
        .isEqualByComparingTo("1.25");

    // A replay after the rate moves is still the original trade
    when(market.tradeUsdToCad()).thenReturn(new BigDecimal("1.400000"));
    String second =
        trade(key, cad).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    assertThat(json.readTree(second)).isEqualTo(json.readTree(first));

    // The same number in USD is a different order
    trade(
            key,
            """
        {"symbol": "ETH", "side": "BUY", "amount": "125.00"}
        """)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REUSED"));
    assertThat(jdbc.queryForObject("SELECT count(*) FROM trades", Integer.class)).isEqualTo(1);
  }

  @Test
  void ordersInUsdHaveNoRate() throws Exception {
    trade(UUID.randomUUID(), buy("BTC", "0.01"))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.fxRate").value(org.hamcrest.Matchers.nullValue()));
    Mockito.verify(market, Mockito.never()).tradeUsdToCad();
  }

  @Test
  void aStaleRatePausesOrdersInCad() throws Exception {
    when(market.tradeUsdToCad())
        .thenThrow(
            new ApiException(
                org.springframework.http.HttpStatus.CONFLICT, ErrorCode.FX_RATE_STALE, "stale"));
    trade(
            UUID.randomUUID(),
            """
        {"symbol": "BTC", "side": "BUY", "amount": "50.00", "currency": "CAD"}
        """)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("FX_RATE_STALE"));
    assertThat(jdbc.queryForObject("SELECT count(*) FROM trades", Integer.class)).isZero();
  }

  // ---------------------------------------------------------------- concurrency and rollback

  @Test
  void concurrentBuysNeverSpendMoreThanTheCash() throws Exception {
    // TC024: 12 buys of $3,000 at once against $10,000: exactly 3 can fill
    List<Callable<Object>> orders = new ArrayList<>();
    for (int i = 0; i < 12; i++) {
      orders.add(
          () -> tradeService.execute(userId, UUID.randomUUID(), order(Side.BUY, "0.06"), null));
    }
    List<Object> results = runTogether(orders);

    assertThat(results).filteredOn(r -> r instanceof TradeService.TradeResult).hasSize(3);
    assertThat(results)
        .filteredOn(r -> r instanceof ApiException e && e.getCode() == ErrorCode.INSUFFICIENT_FUNDS)
        .hasSize(9);
    assertThat(cash()).isEqualByComparingTo("1000.00");
    assertThat(held("BTC")).isEqualByComparingTo("0.18");
  }

  @Test
  void concurrentSellsNeverSellMoreThanIsHeld() throws Exception {
    tradeService.execute(userId, UUID.randomUUID(), order(Side.BUY, "0.1"), null);

    List<Callable<Object>> orders = new ArrayList<>();
    for (int i = 0; i < 8; i++) {
      orders.add(
          () -> tradeService.execute(userId, UUID.randomUUID(), order(Side.SELL, "0.03"), null));
    }
    List<Object> results = runTogether(orders);

    assertThat(results).filteredOn(r -> r instanceof TradeService.TradeResult).hasSize(3);
    assertThat(held("BTC")).isEqualByComparingTo("0.01");
    assertThat(cash()).isEqualByComparingTo("9500.00");
  }

  @Test
  void theSameKeySentTwiceAtOnceTradesOnce() throws Exception {
    // TC025: a double-click races two identical requests
    UUID key = UUID.randomUUID();
    List<Callable<Object>> orders = new ArrayList<>();
    for (int i = 0; i < 6; i++) {
      orders.add(() -> tradeService.execute(userId, key, order(Side.BUY, "0.01"), null));
    }
    List<Object> results = runTogether(orders);

    assertThat(results).allMatch(r -> r instanceof TradeService.TradeResult);
    assertThat(results).filteredOn(r -> ((TradeService.TradeResult) r).created()).hasSize(1);
    assertThat(jdbc.queryForObject("SELECT count(*) FROM trades", Integer.class)).isEqualTo(1);
    assertThat(cash()).isEqualByComparingTo("9500.00");
  }

  @Test
  void aFailureMidTradeRollsEverythingBack() throws Exception {
    // TC029: the ledger write fails after the trade row was written
    doThrow(new IllegalStateException("disk full"))
        .when(ledger)
        .recordTrade(Mockito.any(), Mockito.any(), Mockito.anyBoolean(), Mockito.any());

    IllegalStateException failure =
        catchThrowableOfType(
            IllegalStateException.class,
            () -> tradeService.execute(userId, UUID.randomUUID(), order(Side.BUY, "0.1"), null));

    assertThat(failure).hasMessage("disk full");
    assertThat(jdbc.queryForObject("SELECT count(*) FROM trades", Integer.class)).isZero();
    assertThat(jdbc.queryForObject("SELECT count(*) FROM holdings", Integer.class)).isZero();
    assertThat(cash()).isEqualByComparingTo("10000.00");
  }

  // ---------------------------------------------------------------- reading trades

  @Test
  void receiptsAndHistoryBelongToTheirOwner() throws Exception {
    String id =
        json.readTree(
                trade(UUID.randomUUID(), buy("BTC", "0.01"))
                    .andReturn()
                    .getResponse()
                    .getContentAsString())
            .get("id")
            .asText();
    trade(UUID.randomUUID(), buy("ETH", "1")).andExpect(status().isCreated());

    mvc.perform(get("/api/v1/trades/" + id).cookie(user))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.total").value("500.00"));
    mvc.perform(get("/api/v1/trades").param("size", "1").cookie(user))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalItems").value(2))
        .andExpect(jsonPath("$.items.length()").value(1))
        .andExpect(jsonPath("$.items[0].symbol").value("ETH"));

    // Another user's receipt is a 404, never a 403
    Cookie other = signUp("bob@example.com");
    mvc.perform(get("/api/v1/trades/" + id).cookie(other))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    mvc.perform(get("/api/v1/trades").cookie(other))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalItems").value(0));
  }

  // ---------------------------------------------------------------- helpers

  private void price(String symbol, String price, boolean stale) {
    TrackedAsset asset = TrackedAsset.fromSymbol(symbol).orElseThrow();
    TradeQuote quote =
        new TradeQuote(
            asset, new BigDecimal(price), new Freshness(stale, stale ? "mock" : "live", AS_OF));
    when(market.tradeQuote(Mockito.argThat(s -> s != null && s.equalsIgnoreCase(symbol))))
        .thenReturn(quote);
  }

  /** Credits practice cash the way a completed deposit does. */
  private void fund(UUID id, String amount) {
    UUID bank =
        jdbc.queryForObject(
            "INSERT INTO bank_accounts (user_id, status) VALUES (?, 'ACTIVE') RETURNING id",
            UUID.class,
            id);
    UUID deposit =
        jdbc.queryForObject(
            "INSERT INTO deposits (user_id, bank_account_id, amount, idempotency_key, request_hash,"
                + " status, settlement) VALUES (?, ?, ?, ?, ?, 'COMPLETED', 'SETTLED') RETURNING id",
            UUID.class,
            id,
            bank,
            new BigDecimal(amount),
            UUID.randomUUID(),
            "0".repeat(64));
    jdbc.update(
        "INSERT INTO ledger_entries (user_id, kind, amount, deposit_id) VALUES (?, 'DEPOSIT', ?, ?)",
        id,
        new BigDecimal(amount),
        deposit);
  }

  private BigDecimal cash() {
    return jdbc.queryForObject(
        "SELECT COALESCE(SUM(amount), 0) FROM ledger_entries WHERE user_id = ?",
        BigDecimal.class,
        userId);
  }

  private BigDecimal held(String symbol) {
    return jdbc
        .queryForList(
            "SELECT quantity FROM holdings WHERE user_id = ? AND symbol = ?",
            BigDecimal.class,
            userId,
            symbol)
        .stream()
        .findFirst()
        .orElse(BigDecimal.ZERO);
  }

  private static TradeRequest order(Side side, String quantity) {
    return new TradeRequest("BTC", side, new BigDecimal(quantity), null);
  }

  /** Starts every call at the same moment; each result is its return value or its exception. */
  private static List<Object> runTogether(List<Callable<Object>> calls) throws Exception {
    ExecutorService pool = Executors.newFixedThreadPool(calls.size());
    CountDownLatch start = new CountDownLatch(1);
    try {
      List<Future<Object>> futures = new ArrayList<>();
      for (Callable<Object> call : calls) {
        futures.add(
            pool.submit(
                () -> {
                  start.await();
                  try {
                    return call.call();
                  } catch (ApiException e) {
                    return e;
                  }
                }));
      }
      start.countDown();
      List<Object> results = new ArrayList<>();
      for (Future<Object> f : futures) {
        results.add(f.get(30, TimeUnit.SECONDS));
      }
      return results;
    } finally {
      pool.shutdownNow();
    }
  }

  private ResultActions trade(UUID key, String body) throws Exception {
    return mvc.perform(
        post("/api/v1/trades")
            .with(csrf())
            .cookie(user)
            .header("Idempotency-Key", key.toString())
            .contentType(MediaType.APPLICATION_JSON)
            .content(body));
  }

  private static String buy(String symbol, String quantity) {
    return """
        {"symbol": "%s", "side": "BUY", "quantity": "%s"}
        """
        .formatted(symbol, quantity);
  }

  private static String sell(String symbol, String quantity) {
    return """
        {"symbol": "%s", "side": "SELL", "quantity": "%s"}
        """
        .formatted(symbol, quantity);
  }

  private Cookie signUp(String email) throws Exception {
    return mvc.perform(
            post("/api/v1/auth/register")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"email": "%s", "password": "correct-horse-battery", "displayName": "Ada"}
                    """
                        .formatted(email)))
        .andExpect(status().isCreated())
        .andReturn()
        .getResponse()
        .getCookie(CookieService.ACCESS_COOKIE);
  }
}
