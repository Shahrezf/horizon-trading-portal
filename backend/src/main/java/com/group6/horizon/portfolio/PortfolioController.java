package com.group6.horizon.portfolio;

import com.group6.horizon.portfolio.dto.PortfolioHistory;
import com.group6.horizon.portfolio.dto.PortfolioResponse;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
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

  @GetMapping("/history")
  public PortfolioHistory history(@AuthenticationPrincipal Jwt jwt) {
    return portfolio.history(UUID.fromString(jwt.getSubject()));
  }
}
