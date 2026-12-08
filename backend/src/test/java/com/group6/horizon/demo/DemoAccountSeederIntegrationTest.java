package com.group6.horizon.demo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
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
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.EnumMap;
import java.util.Map;
import java.util.NavigableMap;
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

/** The demo account seeder against Postgres, with known prices (demo account for presentations). */
@SpringBootTest(
    properties = {
      "app.demo.enabled=true",
      "app.demo.email=Demo@Horizon.test",
      "app.demo.password=demo-password-123",
      "app.demo.reset=true"
    })
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, RecordingEmailSender.Config.class})
class DemoAccountSeederIntegrationTest {

  @Autowired private DemoAccountSeeder seeder;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private MockMvc mvc;

  @MockitoBean private MarketService market;

  @DynamicPropertySource
  static void authKey(DynamicPropertyRegistry registry) {
    TestAuthKey.register(registry);
  }

  @BeforeEach
  void prices() {
    // Every coin: a 4-hour close series over 31 days that drifts up from its base price
    when(market.closes(any(), anyInt()))
        .thenAnswer(
            inv -> {
              TrackedAsset asset = inv.getArgument(0);
              BigDecimal base = base(asset);
              NavigableMap<Instant, BigDecimal> series = new TreeMap<>();
              Instant start = Instant.now().minus(31, ChronoUnit.DAYS);
              for (int i = 0; i <= 31 * 6; i++) {
                series.put(
                    start.plus(4L * i, ChronoUnit.HOURS),
                    base.add(base.multiply(BigDecimal.valueOf(i)).movePointLeft(3)));
              }
              return series;
            });
    Map<TrackedAsset, BigDecimal> live = new EnumMap<>(TrackedAsset.class);
    for (TrackedAsset a : TrackedAsset.values()) {
      live.put(a, base(a).multiply(new BigDecimal("1.2")));
    }
    when(market.prices())
        .thenReturn(new PriceBoard(live, new Freshness(false, "live", Instant.now())));
  }

  private static BigDecimal base(TrackedAsset asset) {
    return switch (asset) {
      case BTC -> new BigDecimal("50000.00");
      case ETH -> new BigDecimal("2500.00");
      case SOL -> new BigDecimal("100.00");
      default -> new BigDecimal("5.00");
    };
  }

  @Test
  void buildsAConsistentAccountWithThirtyDaysOfActivity() throws Exception {
    DemoAccountSeeder.Result r = seeder.seed().orElseThrow();
    UUID id = r.userId();

    assertThat(r.skipped()).isZero();
    assertThat(r.conversions()).isEqualTo(3);
    assertThat(r.trades()).isGreaterThan(20);
    assertThat(r.cash()).isPositive();

    // Cash is the ledger, and conversions net to zero in it
    assertThat(sum("SELECT SUM(amount) FROM ledger_entries WHERE user_id = ?", id))
        .isEqualByComparingTo(r.cash());
    assertThat(
            sum(
                "SELECT SUM(l.amount) FROM ledger_entries l JOIN trades t ON t.id = l.trade_id"
                    + " WHERE t.user_id = ? AND t.conversion_id IS NOT NULL",
                id))
        .isEqualByComparingTo("0");
    // Holdings equal the trades, coin by coin
    assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM holdings h WHERE h.user_id = ? AND h.quantity <> (SELECT"
                    + " SUM(CASE WHEN t.side = 'BUY' THEN t.quantity ELSE -t.quantity END) FROM"
                    + " trades t WHERE t.user_id = h.user_id AND t.symbol = h.symbol)",
                Integer.class,
                id))
        .isZero();
    assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM holdings WHERE user_id = ?", Integer.class, id))
        .isGreaterThanOrEqualTo(10);
    // The dashboard's watchlist card is not empty (FR-09)
    assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM watchlist_items WHERE user_id = ?", Integer.class, id))
        .isEqualTo(4);
    // The history starts 29 days back
    assertThat(
            jdbc.queryForObject(
                "SELECT min(created_at) < now() - interval '28 days' FROM ledger_entries"
                    + " WHERE user_id = ?",
                Boolean.class,
                id))
        .isTrue();

    // The account signs in with the configured password and shows 30 days of history
    Cookie session =
        mvc.perform(
                post("/api/v1/auth/login")
                    .with(csrf())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {"email": "demo@horizon.test", "password": "demo-password-123"}
                        """))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getCookie(CookieService.ACCESS_COOKIE);
    mvc.perform(get("/api/v1/portfolio/history").param("tz", "UTC").cookie(session))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.points.length()").value(30));
    mvc.perform(get("/api/v1/auth/me").cookie(session))
        .andExpect(jsonPath("$.onboarding.complete").value(true));
  }

  @Test
  void anExistingDemoAccountIsRebuiltOnlyWithReset() {
    UUID first = seeder.seed().orElseThrow().userId();
    UUID second = seeder.seed().orElseThrow().userId();

    assertThat(second).isNotEqualTo(first);
    assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM users WHERE email = 'demo@horizon.test'", Integer.class))
        .isOne();
  }

  private BigDecimal sum(String sql, UUID id) {
    return jdbc.queryForObject(sql, BigDecimal.class, id);
  }
}
