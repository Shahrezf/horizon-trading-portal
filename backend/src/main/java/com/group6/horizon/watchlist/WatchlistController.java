package com.group6.horizon.watchlist;

import com.group6.horizon.watchlist.dto.WatchlistResponse;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Watchlist endpoints from docs/openapi.yaml (FR-09). The user always comes from the session. */
@RestController
@RequestMapping("/api/v1/watchlist")
public class WatchlistController {

  private final WatchlistService watchlist;

  public WatchlistController(WatchlistService watchlist) {
    this.watchlist = watchlist;
  }

  @GetMapping
  public WatchlistResponse get(@AuthenticationPrincipal Jwt jwt) {
    return watchlist.get(userId(jwt));
  }

  /** PUT, not POST: adding a coin that is already there changes nothing. */
  @PutMapping("/{symbol}")
  public WatchlistResponse add(@AuthenticationPrincipal Jwt jwt, @PathVariable String symbol) {
    return watchlist.add(userId(jwt), symbol);
  }

  @DeleteMapping("/{symbol}")
  public WatchlistResponse remove(@AuthenticationPrincipal Jwt jwt, @PathVariable String symbol) {
    return watchlist.remove(userId(jwt), symbol);
  }

  private static UUID userId(Jwt jwt) {
    return UUID.fromString(jwt.getSubject());
  }
}
