package com.group6.horizon.portfolio;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.group6.horizon.TestAuthKey;
import com.group6.horizon.TestcontainersConfiguration;
import com.group6.horizon.auth.CookieService;
import com.group6.horizon.mail.RecordingEmailSender;
import com.group6.horizon.market.MarketService;
import com.group6.horizon.market.PriceBoard;
import com.group6.horizon.market.TrackedAsset;
import com.group6.horizon.market.dto.Freshness;
import jakarta.servlet.http.Cookie;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * The portfolio dashboard API against Postgres (FR-04, TC010), with prices from a mocked {@link
 * MarketService} so every value is known.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, RecordingEmailSender.Config.class})
class PortfolioIntegrationTest {

  private static final Instant AS_OF = Instant.parse("2026-12-07T12:00:00Z");

  @Autowired private MockMvc mvc;
  @Autowired private JdbcTemplate jdbc;

  @MockitoBean private MarketService market;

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
    when(market.prices())
        .thenReturn(
            new PriceBoard(
                Map.of(
                    TrackedAsset.BTC, new BigDecimal("60000.00"),
                    TrackedAsset.ETH, new BigDecimal("1500.00")),
                new Freshness(false, "live", AS_OF)));
    user = signUp("ada@example.com");
    userId =
        jdbc.queryForObject("SELECT id FROM users WHERE email = 'ada@example.com'", UUID.class);
  }

  @Test
  void holdingsAreValuedAtCurrentPricesWithProfitAndLoss() throws Exception {
    // TC010
    deposit("1000.00", Instant.now());
    holding("BTC", "0.1", "50000");
    holding("ETH", "2", "2000");

    mvc.perform(get("/api/v1/portfolio").cookie(user))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.cashBalance").value("1000.00"))
        .andExpect(jsonPath("$.holdingsValue").value("9000.00"))
        .andExpect(jsonPath("$.totalValue").value("10000.00"))
        // Largest position first
        .andExpect(jsonPath("$.holdings[0].symbol").value("BTC"))
        .andExpect(jsonPath("$.holdings[0].name").value("Bitcoin"))
        .andExpect(jsonPath("$.holdings[0].quantity").value("0.10000000"))
        .andExpect(jsonPath("$.holdings[0].price").value("60000.00"))
        .andExpect(jsonPath("$.holdings[0].value").value("6000.00"))
        .andExpect(jsonPath("$.holdings[0].averageCost").value("50000.00"))
        .andExpect(jsonPath("$.holdings[0].unrealizedPnl").value("1000.00"))
        .andExpect(jsonPath("$.holdings[1].symbol").value("ETH"))
        .andExpect(jsonPath("$.holdings[1].value").value("3000.00"))
        .andExpect(jsonPath("$.holdings[1].unrealizedPnl").value("-1000.00"))
        .andExpect(jsonPath("$.watchlist").isEmpty())
        .andExpect(jsonPath("$.freshness.source").value("live"));
  }

  @Test
  void aNewUserHasAnEmptyPortfolio() throws Exception {
    mvc.perform(get("/api/v1/portfolio").cookie(user))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.cashBalance").value("0.00"))
        .andExpect(jsonPath("$.totalValue").value("0.00"))
        .andExpect(jsonPath("$.holdings").isEmpty());
    mvc.perform(get("/api/v1/portfolio/history").cookie(user))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.points").isEmpty());
  }

  @Test
  void anotherUsersCoinsNeverShowUp() throws Exception {
    deposit("1000.00", Instant.now());
    Cookie other = signUp("bob@example.com");
    holding("BTC", "1", "50000");

    mvc.perform(get("/api/v1/portfolio").cookie(other))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.holdings").isEmpty())
        .andExpect(jsonPath("$.totalValue").value("0.00"));
  }

  @Test
  void historyReplaysCashAndCoinsDayByDay() throws Exception {
    LocalDate today = LocalDate.now(ZoneOffset.UTC);
    deposit("10000.00", noon(today.minusDays(3)));
    buy("BTC", "0.1", "50000", "5000.00", noon(today.minusDays(2)));

    TreeMap<Instant, BigDecimal> closes = new TreeMap<>();
    closes.put(noon(today.minusDays(2)), new BigDecimal("52000"));
    closes.put(noon(today.minusDays(1)), new BigDecimal("55000"));
    when(market.closes(eq(TrackedAsset.BTC), anyInt())).thenReturn(closes);

    mvc.perform(get("/api/v1/portfolio/history").cookie(user))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.points.length()").value(4))
        .andExpect(jsonPath("$.points[0].date").value(today.minusDays(3).toString()))
        .andExpect(jsonPath("$.points[0].value").value("10000.00"))
        // 5,000 cash + 0.1 BTC at that day's close
        .andExpect(jsonPath("$.points[1].value").value("10200.00"))
        .andExpect(jsonPath("$.points[2].value").value("10500.00"))
        // Today uses the live price
        .andExpect(jsonPath("$.points[3].date").value(today.toString()))
        .andExpect(jsonPath("$.points[3].value").value("11000.00"));
  }

  @Test
  void historyCoversAtMostNinetyDays() throws Exception {
    LocalDate today = LocalDate.now(ZoneOffset.UTC);
    deposit("10000.00", noon(today.minusDays(120)));

    mvc.perform(get("/api/v1/portfolio/history").cookie(user))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.points.length()").value(90))
        .andExpect(jsonPath("$.points[0].date").value(today.minusDays(89).toString()))
        .andExpect(jsonPath("$.points[89].date").value(today.toString()))
        .andExpect(jsonPath("$.points[89].value").value("10000.00"));
  }

  @Test
  void daysOlderThanThirtyArePricedFromTheNinetyDayCandles() throws Exception {
    // G6: the 30-day candles start 30 days ago, so older days need the 90-day ones
    LocalDate today = LocalDate.now(ZoneOffset.UTC);
    deposit("10000.00", noon(today.minusDays(60)));
    buy("BTC", "0.1", "50000", "5000.00", noon(today.minusDays(60)));

    TreeMap<Instant, BigDecimal> fine = new TreeMap<>();
    fine.put(noon(today.minusDays(29)), new BigDecimal("58000"));
    TreeMap<Instant, BigDecimal> coarse = new TreeMap<>();
    coarse.put(noon(today.minusDays(60)), new BigDecimal("40000"));
    coarse.put(noon(today.minusDays(44)), new BigDecimal("45000"));
    // Coarser and older than the fine close for the same days; must not be used there
    coarse.put(noon(today.minusDays(28)), new BigDecimal("1"));
    when(market.closes(TrackedAsset.BTC, 30)).thenReturn(fine);
    when(market.closes(TrackedAsset.BTC, 90)).thenReturn(coarse);

    mvc.perform(get("/api/v1/portfolio/history").cookie(user))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.points.length()").value(61))
        // Day 60 ago: 5,000 cash + 0.1 BTC at the 90-day close of 40,000
        .andExpect(jsonPath("$.points[0].value").value("9000.00"))
        // 44 days ago: the next 90-day close
        .andExpect(jsonPath("$.points[16].value").value("9500.00"))
        // 29 days ago: the 30-day close wins over the 90-day series
        .andExpect(jsonPath("$.points[31].value").value("10800.00"))
        .andExpect(jsonPath("$.points[32].value").value("10800.00"));
  }

  @Test
  void historyDaysFollowTheUsersTimeZone() throws Exception {
    // 23:00 UTC is already the next day in Kiritimati (UTC+14), 14 hours ahead
    ZoneId zone = ZoneId.of("Pacific/Kiritimati");
    Instant funded =
        LocalDate.now(ZoneOffset.UTC).minusDays(3).atTime(23, 0).toInstant(ZoneOffset.UTC);
    deposit("10000.00", funded);

    LocalDate firstLocalDay = LocalDate.ofInstant(funded, zone);
    LocalDate today = LocalDate.now(zone);
    int days = (int) (today.toEpochDay() - firstLocalDay.toEpochDay()) + 1;

    mvc.perform(get("/api/v1/portfolio/history").param("tz", zone.getId()).cookie(user))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.points.length()").value(days))
        .andExpect(jsonPath("$.points[0].date").value(firstLocalDay.toString()))
        .andExpect(jsonPath("$.points[0].value").value("10000.00"))
        .andExpect(jsonPath("$.points[" + (days - 1) + "].date").value(today.toString()));

    // Without tz the days are UTC, so the first point is the UTC funding day
    mvc.perform(get("/api/v1/portfolio/history").cookie(user))
        .andExpect(status().isOk())
        .andExpect(
            jsonPath("$.points[0].date")
                .value(LocalDate.ofInstant(funded, ZoneOffset.UTC).toString()));
  }

  @Test
  void historyRefusesAnUnknownTimeZone() throws Exception {
    for (String tz : new String[] {"Mars/Olympus", "+05:00", "UTC'; DROP TABLE users"}) {
      mvc.perform(get("/api/v1/portfolio/history").param("tz", tz).cookie(user))
          .andExpect(status().isBadRequest())
          .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
          .andExpect(jsonPath("$.fieldErrors.tz").value("Unknown time zone."));
    }
  }

  @Test
  void portfolioNeedsASession() throws Exception {
    mvc.perform(get("/api/v1/portfolio")).andExpect(status().isUnauthorized());
  }

  // ---------------------------------------------------------------- helpers

  private static Instant noon(LocalDate day) {
    return day.atTime(12, 0).toInstant(ZoneOffset.UTC);
  }

  private void deposit(String amount, Instant at) {
    UUID bank =
        jdbc.queryForObject(
            "INSERT INTO bank_accounts (user_id, status) VALUES (?, 'ACTIVE') RETURNING id",
            UUID.class,
            userId);
    UUID deposit =
        jdbc.queryForObject(
            "INSERT INTO deposits (user_id, bank_account_id, amount, idempotency_key, request_hash,"
                + " status, settlement) VALUES (?, ?, ?, ?, ?, 'COMPLETED', 'SETTLED') RETURNING id",
            UUID.class,
            userId,
            bank,
            new BigDecimal(amount),
            UUID.randomUUID(),
            "0".repeat(64));
    jdbc.update(
        "INSERT INTO ledger_entries (user_id, kind, amount, deposit_id, created_at)"
            + " VALUES (?, 'DEPOSIT', ?, ?, ?)",
        userId,
        new BigDecimal(amount),
        deposit,
        Timestamp.from(at));
  }

  private void holding(String symbol, String quantity, String averageCost) {
    jdbc.update(
        "INSERT INTO holdings (user_id, symbol, quantity, average_cost) VALUES (?, ?, ?, ?)",
        userId,
        symbol,
        new BigDecimal(quantity),
        new BigDecimal(averageCost));
  }

  private void buy(String symbol, String quantity, String price, String total, Instant at) {
    UUID trade =
        jdbc.queryForObject(
            "INSERT INTO trades (user_id, symbol, side, quantity, price, total, cash_after,"
                + " holding_after, price_source, price_as_of, idempotency_key, request_hash,"
                + " executed_at) VALUES (?, ?, 'BUY', ?, ?, ?, 0, ?, 'live', ?, ?, ?, ?)"
                + " RETURNING id",
            UUID.class,
            userId,
            symbol,
            new BigDecimal(quantity),
            new BigDecimal(price),
            new BigDecimal(total),
            new BigDecimal(quantity),
            Timestamp.from(at),
            UUID.randomUUID(),
            "0".repeat(64),
            Timestamp.from(at));
    jdbc.update(
        "INSERT INTO ledger_entries (user_id, kind, amount, trade_id, created_at)"
            + " VALUES (?, 'TRADE_BUY', ?, ?, ?)",
        userId,
        new BigDecimal(total).negate(),
        trade,
        Timestamp.from(at));
    holding(symbol, quantity, price);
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
