package com.group6.horizon.watchlist;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.group6.horizon.TestAuthKey;
import com.group6.horizon.TestcontainersConfiguration;
import com.group6.horizon.Together;
import com.group6.horizon.auth.CookieService;
import com.group6.horizon.mail.RecordingEmailSender;
import com.group6.horizon.market.MarketService;
import com.group6.horizon.market.PriceBoard;
import com.group6.horizon.market.dto.AssetList;
import com.group6.horizon.market.dto.AssetQuote;
import com.group6.horizon.market.dto.Freshness;
import jakarta.servlet.http.Cookie;
import java.time.Instant;
import java.util.List;
import java.util.Map;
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

/** The watchlist API and the dashboard's watchlist card against Postgres (FR-09, TC017). */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, RecordingEmailSender.Config.class})
class WatchlistIntegrationTest {

  private static final Freshness LIVE =
      new Freshness(false, "live", Instant.parse("2026-12-07T12:00:00Z"));

  @Autowired private MockMvc mvc;
  @Autowired private JdbcTemplate jdbc;

  @MockitoBean private MarketService market;

  private Cookie user;

  @DynamicPropertySource
  static void authKey(DynamicPropertyRegistry registry) {
    TestAuthKey.register(registry);
  }

  @BeforeEach
  void setUp() throws Exception {
    jdbc.execute("TRUNCATE audit_log, refresh_sessions, users RESTART IDENTITY CASCADE");
    when(market.prices()).thenReturn(new PriceBoard(Map.of(), LIVE));
    when(market.listAssets())
        .thenReturn(
            new AssetList(List.of(quote("BTC", "Bitcoin"), quote("ETH", "Ethereum")), LIVE));
    user = signUp("ada@example.com");
  }

  @Test
  void anAddedCoinIsSavedAndShowsOnTheDashboard() throws Exception {
    // TC017: click add → the coin is in watchlist_items and on the dashboard watchlist
    mvc.perform(put("/api/v1/watchlist/eth").with(csrf()).cookie(user))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.symbols[0]").value("ETH"));
    mvc.perform(put("/api/v1/watchlist/BTC").with(csrf()).cookie(user))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.symbols.length()").value(2));

    Integer rows =
        jdbc.queryForObject(
            "SELECT count(*) FROM watchlist_items w JOIN users u ON u.id = w.user_id"
                + " WHERE u.email = 'ada@example.com'",
            Integer.class);
    assertThat(rows).isEqualTo(2);

    // In the order they were added
    mvc.perform(get("/api/v1/portfolio").cookie(user))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.watchlist.length()").value(2))
        .andExpect(jsonPath("$.watchlist[0].symbol").value("ETH"))
        .andExpect(jsonPath("$.watchlist[0].price").value("100.00"))
        .andExpect(jsonPath("$.watchlist[1].symbol").value("BTC"));
  }

  @Test
  void addingTwiceKeepsOneRowAndRemovingTakesItOff() throws Exception {
    mvc.perform(put("/api/v1/watchlist/BTC").with(csrf()).cookie(user)).andExpect(status().isOk());
    mvc.perform(put("/api/v1/watchlist/BTC").with(csrf()).cookie(user))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.symbols.length()").value(1));

    mvc.perform(delete("/api/v1/watchlist/BTC").with(csrf()).cookie(user))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.symbols").isEmpty());
    // Removing a coin that is not there is fine too
    mvc.perform(delete("/api/v1/watchlist/BTC").with(csrf()).cookie(user))
        .andExpect(status().isOk());
    mvc.perform(get("/api/v1/portfolio").cookie(user)).andExpect(jsonPath("$.watchlist").isEmpty());
  }

  @Test
  void aCoinHorizonDoesNotListIsRefused() throws Exception {
    mvc.perform(put("/api/v1/watchlist/NOPE").with(csrf()).cookie(user))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("UNKNOWN_ASSET"));
    mvc.perform(get("/api/v1/watchlist").cookie(user)).andExpect(jsonPath("$.symbols").isEmpty());
  }

  @Test
  void addingTheSameCoinAtOnceKeepsOneRow() throws Exception {
    List<Object> statuses =
        Together.times(
            5,
            () ->
                mvc.perform(put("/api/v1/watchlist/BTC").with(csrf()).cookie(user))
                    .andReturn()
                    .getResponse()
                    .getStatus());

    assertThat(statuses).containsOnly(200);
    assertThat(jdbc.queryForObject("SELECT count(*) FROM watchlist_items", Integer.class))
        .isEqualTo(1);
  }

  @Test
  void eachUserSeesOnlyTheirOwnWatchlist() throws Exception {
    mvc.perform(put("/api/v1/watchlist/BTC").with(csrf()).cookie(user)).andExpect(status().isOk());
    Cookie other = signUp("bob@example.com");

    mvc.perform(get("/api/v1/watchlist").cookie(other))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.symbols").isEmpty());
    mvc.perform(get("/api/v1/portfolio").cookie(other))
        .andExpect(jsonPath("$.watchlist").isEmpty());
  }

  @Test
  void changesNeedASessionAndACsrfToken() throws Exception {
    mvc.perform(put("/api/v1/watchlist/BTC").with(csrf())).andExpect(status().isUnauthorized());
    mvc.perform(put("/api/v1/watchlist/BTC").cookie(user))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("CSRF_INVALID"));
    mvc.perform(get("/api/v1/watchlist").cookie(user)).andExpect(jsonPath("$.symbols").isEmpty());
  }

  private static AssetQuote quote(String symbol, String name) {
    return new AssetQuote(symbol, name, "100.00", "1.00", null, List.of(), "0.00");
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
