package com.group6.horizon.admin;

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
 * The admin audit view, access control and demo reset against Postgres (FR-12, TC021, TC028,
 * NFR-09). Startup demo seeding is off; the demo account is only built by the reset.
 */
@SpringBootTest(
    properties = {
      "app.admin.emails=Admin@Example.com",
      "app.demo.email=demo@horizon.test",
      "app.demo.password=demo-password-123"
    })
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, RecordingEmailSender.Config.class})
class AdminIntegrationTest {

  private static final String PASSWORD = "correct-horse-battery";

  @Autowired private MockMvc mvc;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private AdminRoles roles;

  @MockitoBean private MarketService market;

  private Cookie trader;
  private Cookie admin;

  @DynamicPropertySource
  static void authKey(DynamicPropertyRegistry registry) {
    TestAuthKey.register(registry);
  }

  @BeforeEach
  void setUp() throws Exception {
    jdbc.execute(
        "TRUNCATE holdings, trades, conversions, ledger_entries, deposits, bank_accounts,"
            + " brokerage_accounts, audit_log, refresh_sessions, users RESTART IDENTITY CASCADE");
    prices();
    trader = signUp("trader@example.com");
    signUp("admin@example.com");
    roles.apply();
    // The role is in the access token, so the admin signs in again to get it
    admin = login("admin@example.com");
  }

  @Test
  void aTraderIsRefusedAndTheAttemptIsAudited() throws Exception {
    // TC028
    mvc.perform(get("/api/v1/admin/audit").cookie(trader))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    mvc.perform(post("/api/v1/admin/demo/reset").with(csrf()).cookie(trader))
        .andExpect(status().isForbidden());

    assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM audit_log a JOIN users u ON u.id = a.user_id WHERE"
                    + " a.event_type = 'FORBIDDEN' AND u.email = 'trader@example.com'"
                    + " AND a.detail ->> 'path' LIKE '/api/v1/admin/%'",
                Integer.class))
        .isEqualTo(2);
    assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM users WHERE email = 'demo@horizon.test'", Integer.class))
        .isZero();
  }

  @Test
  void signedOutRequestsGet401() throws Exception {
    mvc.perform(get("/api/v1/admin/audit")).andExpect(status().isUnauthorized());
  }

  @Test
  void anAdminSeesSecurityEventsNewestFirst() throws Exception {
    // TC021: the trader's refused request shows up in the admin view, with who did it
    mvc.perform(get("/api/v1/admin/audit").cookie(trader)).andExpect(status().isForbidden());

    mvc.perform(get("/api/v1/admin/audit").cookie(admin))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.items[0].eventType").value("FORBIDDEN"))
        .andExpect(jsonPath("$.items[0].userEmail").value("trader@example.com"))
        .andExpect(jsonPath("$.items[0].detail.path").value("/api/v1/admin/audit"))
        .andExpect(jsonPath("$.page").value(0))
        .andExpect(jsonPath("$.size").value(50));

    mvc.perform(get("/api/v1/admin/audit?type=ADMIN_ROLE_GRANTED").cookie(admin))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalItems").value(1))
        .andExpect(jsonPath("$.items[0].userEmail").value("admin@example.com"));
  }

  @Test
  void pagingAndFiltersAreChecked() throws Exception {
    mvc.perform(get("/api/v1/admin/audit?type=NOPE").cookie(admin))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.fieldErrors.type").exists());
    mvc.perform(get("/api/v1/admin/audit?size=101").cookie(admin))
        .andExpect(status().isBadRequest());
    mvc.perform(get("/api/v1/admin/audit?size=1&page=1").cookie(admin))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.items.length()").value(1));
  }

  @Test
  void adminEmailsIsTheWholeList() {
    jdbc.update("UPDATE users SET role = 'ADMIN' WHERE email = 'trader@example.com'");
    roles.apply();

    assertThat(
            jdbc.queryForList(
                "SELECT email FROM users WHERE role = 'ADMIN' ORDER BY email", String.class))
        .containsExactly("admin@example.com");
    assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM audit_log WHERE event_type = 'ADMIN_ROLE_REVOKED'",
                Integer.class))
        .isOne();
  }

  @Test
  void theDemoResetRebuildsOnlyTheDemoAccountAndIsAudited() throws Exception {
    mvc.perform(get("/api/v1/admin/demo").cookie(admin))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.configured").value(true))
        .andExpect(jsonPath("$.exists").value(false));

    // CSRF still applies to admins
    mvc.perform(post("/api/v1/admin/demo/reset").cookie(admin))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("CSRF_INVALID"));

    mvc.perform(post("/api/v1/admin/demo/reset").with(csrf()).cookie(admin))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.email").value("demo@horizon.test"));
    mvc.perform(post("/api/v1/admin/demo/reset").with(csrf()).cookie(admin))
        .andExpect(status().isOk());

    assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM users WHERE email = 'demo@horizon.test'", Integer.class))
        .isOne();
    // Other accounts are untouched
    assertThat(jdbc.queryForObject("SELECT count(*) FROM users", Integer.class)).isEqualTo(3);
    assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM audit_log a JOIN users u ON u.id = a.user_id"
                    + " WHERE a.event_type = 'ADMIN_DEMO_RESET' AND u.email = 'admin@example.com'",
                Integer.class))
        .isEqualTo(2);
    mvc.perform(get("/api/v1/admin/demo").cookie(admin))
        .andExpect(jsonPath("$.exists").value(true));
  }

  private void prices() {
    when(market.closes(any(), anyInt()))
        .thenAnswer(
            inv -> {
              TrackedAsset asset = inv.getArgument(0);
              NavigableMap<Instant, BigDecimal> series = new TreeMap<>();
              Instant start = Instant.now().minus(31, ChronoUnit.DAYS);
              for (int i = 0; i <= 31 * 6; i++) {
                series.put(start.plus(4L * i, ChronoUnit.HOURS), base(asset));
              }
              return series;
            });
    Map<TrackedAsset, BigDecimal> live = new EnumMap<>(TrackedAsset.class);
    for (TrackedAsset a : TrackedAsset.values()) {
      live.put(a, base(a));
    }
    when(market.prices())
        .thenReturn(new PriceBoard(live, new Freshness(false, "live", Instant.now())));
  }

  private static BigDecimal base(TrackedAsset asset) {
    return switch (asset) {
      case BTC -> new BigDecimal("50000.00");
      case ETH -> new BigDecimal("2500.00");
      default -> new BigDecimal("5.00");
    };
  }

  private Cookie signUp(String email) throws Exception {
    return mvc.perform(
            post("/api/v1/auth/register")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"email": "%s", "password": "%s", "displayName": "Ada"}
                    """
                        .formatted(email, PASSWORD)))
        .andExpect(status().isCreated())
        .andReturn()
        .getResponse()
        .getCookie(CookieService.ACCESS_COOKIE);
  }

  private Cookie login(String email) throws Exception {
    return mvc.perform(
            post("/api/v1/auth/login")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"email": "%s", "password": "%s"}
                    """
                        .formatted(email, PASSWORD)))
        .andExpect(status().isOk())
        .andReturn()
        .getResponse()
        .getCookie(CookieService.ACCESS_COOKIE);
  }
}
