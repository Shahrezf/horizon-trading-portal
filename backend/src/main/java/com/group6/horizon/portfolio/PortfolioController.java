package com.group6.horizon.portfolio;

import com.group6.horizon.common.ApiException;
import com.group6.horizon.portfolio.dto.PortfolioHistory;
import com.group6.horizon.portfolio.dto.PortfolioResponse;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Portfolio endpoints from docs/openapi.yaml (FR-04). The user always comes from the session. */
@RestController
@RequestMapping("/api/v1/portfolio")
public class PortfolioController {

  private final PortfolioService portfolio;

  public PortfolioController(PortfolioService portfolio) {
    this.portfolio = portfolio;
  }

  @GetMapping
  public PortfolioResponse get(@AuthenticationPrincipal Jwt jwt) {
    return portfolio.portfolio(UUID.fromString(jwt.getSubject()));
  }

  /**
   * {@code tz} is the browser's IANA time zone (e.g. America/Los_Angeles), so each point is the
   * user's own day. Without it the days are UTC.
   */
  @GetMapping("/history")
  public PortfolioHistory history(
      @AuthenticationPrincipal Jwt jwt, @RequestParam(required = false) String tz) {
    return portfolio.history(UUID.fromString(jwt.getSubject()), zone(tz));
  }

  private static ZoneId zone(String tz) {
    if (tz == null || tz.isBlank()) {
      return ZoneOffset.UTC;
    }
    // Region names only (America/Los_Angeles); fixed offsets like +05:00 are refused too
    if (tz.length() > 64 || !ZoneId.getAvailableZoneIds().contains(tz)) {
      throw ApiException.invalidField("tz", "Unknown time zone.");
    }
    return ZoneId.of(tz);
  }
}
