package com.group6.horizon.market;

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.group6.horizon.TestAuthKey;
import com.group6.horizon.audit.AuditLogService;
import com.group6.horizon.common.ApiException;
import com.group6.horizon.common.ErrorCode;
import com.group6.horizon.config.JwtConfig;
import com.group6.horizon.config.SecurityConfig;
import com.group6.horizon.market.dto.AssetList;
import com.group6.horizon.market.dto.AssetQuote;
import com.group6.horizon.market.dto.Freshness;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Market endpoints over HTTP: session required, JSON shape and ProblemDetail errors. */
@WebMvcTest(controllers = MarketController.class)
@Import({SecurityConfig.class, JwtConfig.class})
class MarketControllerTest {

  @Autowired private MockMvc mvc;

  @MockitoBean private MarketService market;
  @MockitoBean private AuditLogService audit;

  @DynamicPropertySource
  static void authKey(DynamicPropertyRegistry registry) {
    TestAuthKey.register(registry);
  }

  @Test
  void marketDataNeedsASession() throws Exception {
    mvc.perform(get("/api/v1/market/assets")).andExpect(status().isUnauthorized());
  }

  @Test
  void listReturnsQuotesWithDecimalStringsAndFreshness() throws Exception {
    when(market.listAssets())
        .thenReturn(
            new AssetList(
                List.of(
                    new AssetQuote(
                        "BTC",
                        "Bitcoin",
                        "65012.34",
                        "1.2500",
                        null,
                        List.of("64000.00"),
                        "1280000000000.00")),
                new Freshness(false, "live", Instant.parse("2026-11-03T12:00:00Z"))));

    mvc.perform(get("/api/v1/market/assets").with(jwt()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.assets[0].symbol").value("BTC"))
        .andExpect(jsonPath("$.assets[0].price").value("65012.34"))
        .andExpect(jsonPath("$.assets[0].sparkline[0]").value("64000.00"))
        .andExpect(jsonPath("$.assets[0].marketCap").value("1280000000000.00"))
        .andExpect(jsonPath("$.freshness.source").value("live"))
        .andExpect(jsonPath("$.freshness.stale").value(false))
        .andExpect(jsonPath("$.freshness.asOf").value("2026-11-03T12:00:00Z"));
  }

  @Test
  void unknownCoinIsAProblemDetail404() throws Exception {
    when(market.getAsset("NOPE"))
        .thenThrow(
            new ApiException(
                HttpStatus.NOT_FOUND, ErrorCode.UNKNOWN_ASSET, "Horizon does not list that coin."));

    mvc.perform(get("/api/v1/market/assets/NOPE").with(jwt()))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("UNKNOWN_ASSET"));
  }

  @Test
  void nonNumericDaysIs400() throws Exception {
    mvc.perform(get("/api/v1/market/assets/BTC/ohlc").param("days", "week").with(jwt()))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
  }
}
