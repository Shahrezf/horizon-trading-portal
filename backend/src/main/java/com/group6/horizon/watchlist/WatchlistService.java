package com.group6.horizon.watchlist;

import com.group6.horizon.common.ApiException;
import com.group6.horizon.common.ErrorCode;
import com.group6.horizon.market.TrackedAsset;
import com.group6.horizon.watchlist.dto.WatchlistResponse;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Adds and removes coins on the user's watchlist (FR-09, TC017). Only coins Horizon lists can be
 * added, so the list never holds a ticker without a price. Adding and removing are idempotent.
 */
@Service
public class WatchlistService {

  private final WatchlistRepository repository;

  public WatchlistService(WatchlistRepository repository) {
    this.repository = repository;
  }

  @Transactional(readOnly = true)
  public WatchlistResponse get(UUID userId) {
    return new WatchlistResponse(repository.symbols(userId));
  }

  @Transactional
  public WatchlistResponse add(UUID userId, String symbol) {
    repository.add(userId, tracked(symbol).name());
    return get(userId);
  }

  @Transactional
  public WatchlistResponse remove(UUID userId, String symbol) {
    repository.remove(userId, tracked(symbol).name());
    return get(userId);
  }

  private static TrackedAsset tracked(String symbol) {
    return TrackedAsset.fromSymbol(symbol)
        .orElseThrow(
            () ->
                new ApiException(
                    HttpStatus.NOT_FOUND,
                    ErrorCode.UNKNOWN_ASSET,
                    "Horizon does not list that coin."));
  }
}
