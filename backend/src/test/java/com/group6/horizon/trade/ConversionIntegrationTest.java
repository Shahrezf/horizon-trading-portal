package com.group6.horizon.trade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.group6.horizon.TestAuthKey;
import com.group6.horizon.TestcontainersConfiguration;
import com.group6.horizon.Together;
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
import com.group6.horizon.trade.dto.ConversionRequest;
import com.group6.horizon.trade.dto.TradeRequest;
import com.group6.horizon.wallet.Ledger;
import jakarta.servlet.http.Cookie;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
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
 * Coin-to-coin conversion end to end against Postgres (F8, FR-06 to FR-08). Prices come from a
 * mocked {@link MarketService}; the rounding rules are in {@code ConversionPricingTest}.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, RecordingEmailSender.Config.class})
class ConversionIntegrationTest {

  private static final Instant AS_OF = Instant.parse("2026-12-07T12:00:00Z");

  @Autowired private MockMvc mvc;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private AuditLogRepository auditLog;
  @Autowired private ObjectMapper json;
  @Autowired private TradeService tradeService;
  @Autowired private ConversionService conversionService;

  @MockitoBean private MarketService market;
  @MockitoSpyBean private Ledger ledger;

  private final Map<String, String> prices = new ConcurrentHashMap<>();
  private volatile boolean stale;
  private Cookie user;
  private UUID userId;

  @DynamicPropertySource
  static void authKey(DynamicPropertyRegistry registry) {
    TestAuthKey.register(registry);
  }

  @BeforeEach
  void setUp() throws Exception {
    jdbc.execute(
        "TRUNCATE conversions, holdings, trades, ledger_entries, deposits, bank_accounts,"
            + " brokerage_accounts, audit_log, refresh_sessions, users RESTART IDENTITY CASCADE");
    prices.clear();
    stale = false;
    prices.put("BTC", "50000.00");
    prices.put("ETH", "2500.00");
    prices.put("SOL", "100.00");
    when(market.tradeQuote(anyString())).thenAnswer(inv -> quote(inv.getArgument(0)));
    when(market.tradeQuotes(anyString(), anyString()))
        .thenAnswer(inv -> List.of(quote(inv.getArgument(0)), quote(inv.getArgument(1))));
    user = signUp("ada@example.com");
    userId =
        jdbc.queryForObject("SELECT id FROM users WHERE email = 'ada@example.com'", UUID.class);
    fund(userId, "10000.00");
    buy("SOL", "10"); // $1,000 of SOL; cash 9,000
  }

  @AfterEach
  void resetSpy() {
    Mockito.reset(ledger);
  }

  // ---------------------------------------------------------------- converting

  @Test
  void convertSellsOneCoinAndBuysAnotherWithTheFeeAndCashUnchanged() throws Exception {
    // 5 SOL at $100 = $500.00; fee 0.5% = $2.50; $497.50 buys 0.199 ETH at $2,500
    convert(
            UUID.randomUUID(),
            """
        {"fromSymbol": "sol", "toSymbol": "ETH", "quantity": "5", "price": "1.00"}
        """)
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.fromSymbol").value("SOL"))
        .andExpect(jsonPath("$.toSymbol").value("ETH"))
        .andExpect(jsonPath("$.fromQuantity").value("5.00000000"))
        .andExpect(jsonPath("$.toQuantity").value("0.19900000"))
        .andExpect(jsonPath("$.fromPrice").value("100.00"))
        .andExpect(jsonPath("$.toPrice").value("2500.00"))
        .andExpect(jsonPath("$.rate").value("0.04"))
        .andExpect(jsonPath("$.proceeds").value("500.00"))
        .andExpect(jsonPath("$.feePercent").value("0.50"))
        .andExpect(jsonPath("$.fee").value("2.50"))
        .andExpect(jsonPath("$.fromHoldingAfter").value("5.00000000"))
        .andExpect(jsonPath("$.toHoldingAfter").value("0.19900000"))
        .andExpect(jsonPath("$.sellTradeId").exists())
        .andExpect(jsonPath("$.buyTradeId").exists());

    assertThat(cash()).isEqualByComparingTo("9000.00");
    assertThat(held("SOL")).isEqualByComparingTo("5");
    assertThat(held("ETH")).isEqualByComparingTo("0.199");
    // The new coin's cost is the full proceeds, fee included
    assertThat(
            jdbc.queryForObject(
                "SELECT average_cost FROM holdings WHERE symbol = 'ETH'", BigDecimal.class))
        .isEqualByComparingTo("2512.56281407");
    assertThat(
            jdbc.queryForList(
                "SELECT l.amount FROM ledger_entries l JOIN trades t ON t.id = l.trade_id"
                    + " WHERE t.conversion_id IS NOT NULL ORDER BY l.amount",
                BigDecimal.class))
        .usingElementComparator(BigDecimal::compareTo)
        .containsExactly(new BigDecimal("-500.00"), new BigDecimal("500.00"));
    assertThat(
            jdbc.queryForList(
                "SELECT side || ':' || fee FROM trades WHERE conversion_id IS NOT NULL"
                    + " ORDER BY side",
                String.class))
        .containsExactly("BUY:2.50", "SELL:0.00");
    assertThat(auditLog.findAll())
        .anyMatch(e -> e.getEventType() == AuditEvent.CONVERSION_EXECUTED);
  }

  @Test
  void convertingTheWholeHoldingByAmountClosesThePosition() throws Exception {
    // $1,000.00 of SOL is all 10; fee $5.00; $995.00 buys 0.0199 BTC
    convert(
            UUID.randomUUID(),
            """
        {"fromSymbol": "SOL", "toSymbol": "BTC", "amount": "1000.00"}
        """)
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.fromQuantity").value("10.00000000"))
        .andExpect(jsonPath("$.toQuantity").value("0.01990000"))
        .andExpect(jsonPath("$.fromHoldingAfter").value("0.00000000"));

    assertThat(held("SOL")).isEqualByComparingTo("0");
    assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM holdings WHERE symbol = 'SOL'", Integer.class))
        .isZero();
    assertThat(cash()).isEqualByComparingTo("9000.00");
  }

  @Test
  void anAmountInCadIsConvertedToUsdFirst() throws Exception {
    // G9: CA$625.00 at 1.25 is $500.00 of SOL, as in the test above
    when(market.tradeUsdToCad()).thenReturn(new BigDecimal("1.250000"));
    convert(
            UUID.randomUUID(),
            """
        {"fromSymbol": "SOL", "toSymbol": "ETH", "amount": "625.00", "currency": "CAD"}
        """)
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.proceeds").value("500.00"))
        .andExpect(jsonPath("$.fromQuantity").value("5.00000000"))
        .andExpect(jsonPath("$.fxRate").value("1.250000"));
    assertThat(jdbc.queryForObject("SELECT fx_rate FROM conversions", BigDecimal.class))
        .isEqualByComparingTo("1.25");
  }

  @Test
  void previewShowsTheConversionWithoutSavingIt() throws Exception {
    mvc.perform(
            post("/api/v1/trades/convert/preview")
                .with(csrf())
                .cookie(user)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"fromSymbol": "SOL", "toSymbol": "ETH", "quantity": "5"}
                    """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.toQuantity").value("0.19900000"))
        .andExpect(jsonPath("$.fee").value("2.50"))
        .andExpect(jsonPath("$.fromHoldingAfter").value("5.00000000"))
        .andExpect(jsonPath("$.toHoldingAfter").value("0.19900000"))
        .andExpect(jsonPath("$.priceAsOf").exists());

    assertThat(jdbc.queryForObject("SELECT count(*) FROM conversions", Integer.class)).isZero();
    assertThat(held("SOL")).isEqualByComparingTo("10");
  }

  // ---------------------------------------------------------------- refusals

  @Test
  void convertingMoreThanIsHeldIsRefusedAndAudited() throws Exception {
    convert(UUID.randomUUID(), body("SOL", "ETH", "10.00000001"))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("INSUFFICIENT_HOLDINGS"));
    convert(UUID.randomUUID(), body("BTC", "ETH", "0.1"))
        .andExpect(status().isUnprocessableEntity());

    assertThat(jdbc.queryForObject("SELECT count(*) FROM conversions", Integer.class)).isZero();
    assertThat(held("SOL")).isEqualByComparingTo("10");
    assertThat(auditLog.findAll())
        .filteredOn(e -> e.getEventType() == AuditEvent.CONVERSION_REJECTED)
        .hasSize(2);
  }

  @Test
  void stalePricesPauseConversions() throws Exception {
    stale = true;
    convert(UUID.randomUUID(), body("SOL", "ETH", "1"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("PRICE_STALE"));
    assertThat(held("SOL")).isEqualByComparingTo("10");
  }

  @Test
  void badConversionsAreValidationErrors() throws Exception {
    convert(UUID.randomUUID(), body("SOL", "sol", "1"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.fieldErrors.toSymbol").exists());
    convert(
            UUID.randomUUID(),
            """
        {"fromSymbol": "SOL", "toSymbol": "ETH"}
        """)
        .andExpect(status().isBadRequest());
    convert(
            UUID.randomUUID(),
            """
        {"fromSymbol": "SOL", "toSymbol": "ETH", "quantity": "1", "amount": "10.00"}
        """)
        .andExpect(status().isBadRequest());
    // $0.01 of SOL: the $0.01 fee leaves nothing to buy with
    convert(UUID.randomUUID(), body("SOL", "ETH", "0.0001"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.fieldErrors.quantity").exists());
    assertThat(jdbc.queryForObject("SELECT count(*) FROM conversions", Integer.class)).isZero();
  }

  // ---------------------------------------------------------------- idempotency

  @Test
  void replayingAKeyReturnsTheOriginalReceiptWithoutConvertingTwice() throws Exception {
    UUID key = UUID.randomUUID();
    String first =
        convert(key, body("SOL", "ETH", "5"))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    prices.put("ETH", "1000.00");
    String second =
        convert(key, body("SOL", "ETH", "5.00000000"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();

    assertThat(json.readTree(second)).isEqualTo(json.readTree(first));
    assertThat(jdbc.queryForObject("SELECT count(*) FROM conversions", Integer.class)).isOne();
    assertThat(held("ETH")).isEqualByComparingTo("0.199");
  }

  @Test
  void reusingAKeyForADifferentConversionIsAConflict() throws Exception {
    UUID key = UUID.randomUUID();
    convert(key, body("SOL", "ETH", "5")).andExpect(status().isCreated());
    convert(key, body("SOL", "BTC", "5"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REUSED"));
  }

  @Test
  void theSameKeySentTwiceAtOnceConvertsOnce() throws Exception {
    UUID key = UUID.randomUUID();
    List<Callable<Object>> calls = new ArrayList<>();
    for (int i = 0; i < 6; i++) {
      calls.add(() -> conversionService.execute(userId, key, request("SOL", "ETH", "1"), null));
    }
    List<Object> results = runTogether(calls);

    assertThat(results).allMatch(r -> r instanceof ConversionService.ConversionResult);
    assertThat(results)
        .filteredOn(r -> ((ConversionService.ConversionResult) r).created())
        .hasSize(1);
    assertThat(held("SOL")).isEqualByComparingTo("9");
  }

  // ---------------------------------------------------------------- concurrency and rollback

  @Test
  void oppositeConversionsAtOnceDontDeadlockAndKeepEveryCoin() throws Exception {
    buy("ETH", "0.4"); // $1,000 of ETH
    List<Callable<Object>> calls = new ArrayList<>();
    for (int i = 0; i < 6; i++) {
      calls.add(
          () ->
              conversionService.execute(
                  userId, UUID.randomUUID(), request("SOL", "ETH", "1"), null));
      calls.add(
          () ->
              conversionService.execute(
                  userId, UUID.randomUUID(), request("ETH", "SOL", "0.04"), null));
    }
    List<Object> results = runTogether(calls);

    assertThat(results).allMatch(r -> r instanceof ConversionService.ConversionResult);
    // SOL: 10 - 6 + 6 x (100 - 0.50) / 100 = 9.97; ETH: 0.4 - 0.24 + 6 x 99.50 / 2500 = 0.3988
    assertThat(held("SOL")).isEqualByComparingTo("9.97");
    assertThat(held("ETH")).isEqualByComparingTo("0.3988");
    assertThat(cash()).isEqualByComparingTo("8000.00");
  }

  @Test
  void aFailureOnTheBuyLegRollsEverythingBack() throws Exception {
    doCallRealMethod()
        .doThrow(new IllegalStateException("disk full"))
        .when(ledger)
        .recordTrade(Mockito.any(), Mockito.any(), Mockito.anyBoolean(), Mockito.any());

    IllegalStateException failure =
        catchThrowableOfType(
            IllegalStateException.class,
            () ->
                conversionService.execute(
                    userId, UUID.randomUUID(), request("SOL", "ETH", "5"), null));

    assertThat(failure).hasMessage("disk full");
    assertThat(jdbc.queryForObject("SELECT count(*) FROM conversions", Integer.class)).isZero();
    assertThat(jdbc.queryForObject("SELECT count(*) FROM trades", Integer.class)).isOne();
    assertThat(held("SOL")).isEqualByComparingTo("10");
    assertThat(held("ETH")).isEqualByComparingTo("0");
    assertThat(cash()).isEqualByComparingTo("9000.00");
  }

  // ---------------------------------------------------------------- reading

  @Test
  void sellsAndConversionsOfOneCoinAtOnceNeverUseMoreThanIsHeld() throws Exception {
    // T20: the trade engine and the conversion engine lock the same holding row, so 12
    // orders for 1 SOL each against 10 SOL held let exactly 10 through
    List<Callable<Object>> calls = new ArrayList<>();
    for (int i = 0; i < 6; i++) {
      calls.add(
          () ->
              tradeService.execute(
                  userId,
                  UUID.randomUUID(),
                  new TradeRequest("SOL", Side.SELL, BigDecimal.ONE, null),
                  null));
      calls.add(
          () ->
              conversionService.execute(
                  userId, UUID.randomUUID(), request("SOL", "ETH", "1"), null));
    }
    List<Object> results = Together.run(calls);

    assertThat(results).filteredOn(r -> !(r instanceof Exception)).hasSize(10);
    assertThat(results)
        .filteredOn(r -> r instanceof Exception)
        .hasSize(2)
        .allSatisfy(
            r ->
                assertThat(((ApiException) r).getCode())
                    .isEqualTo(ErrorCode.INSUFFICIENT_HOLDINGS));
    assertThat(held("SOL")).isEqualByComparingTo("0");
    assertThat(cash()).isGreaterThanOrEqualTo(BigDecimal.ZERO);
  }

  @Test
  void receiptsBelongToTheirOwnerAndHistoryShowsBothLegs() throws Exception {
    String id =
        json.readTree(
                convert(UUID.randomUUID(), body("SOL", "ETH", "5"))
                    .andReturn()
                    .getResponse()
                    .getContentAsString())
            .get("id")
            .asText();

    mvc.perform(get("/api/v1/trades/conversions/" + id).cookie(user))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.fee").value("2.50"));
    mvc.perform(get("/api/v1/trades").cookie(user))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalItems").value(3))
        .andExpect(jsonPath("$.items[?(@.conversionId == '%s')]".formatted(id)).isArray())
        .andExpect(jsonPath("$.items[?(@.fee == '2.50')].side").value("BUY"));

    Cookie other = signUp("bob@example.com");
    mvc.perform(get("/api/v1/trades/conversions/" + id).cookie(other))
        .andExpect(status().isNotFound());
  }

  // ---------------------------------------------------------------- helpers

  private TradeQuote quote(String symbol) {
    TrackedAsset asset = TrackedAsset.fromSymbol(symbol).orElseThrow();
    return new TradeQuote(
        asset,
        new BigDecimal(prices.get(asset.name())),
        new Freshness(stale, stale ? "mock" : "live", AS_OF));
  }

  private void buy(String symbol, String quantity) {
    tradeService.execute(
        userId,
        UUID.randomUUID(),
        new TradeRequest(symbol, Side.BUY, new BigDecimal(quantity), null),
        null);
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

  private static ConversionRequest request(String from, String to, String quantity) {
    return new ConversionRequest(from, to, new BigDecimal(quantity), null);
  }

  private static String body(String from, String to, String quantity) {
    return """
        {"fromSymbol": "%s", "toSymbol": "%s", "quantity": "%s"}
        """
        .formatted(from, to, quantity);
  }

  private ResultActions convert(UUID key, String body) throws Exception {
    return mvc.perform(
        post("/api/v1/trades/convert")
            .with(csrf())
            .cookie(user)
            .header("Idempotency-Key", key.toString())
            .contentType(MediaType.APPLICATION_JSON)
            .content(body));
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
