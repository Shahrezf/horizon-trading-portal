package com.group6.horizon.watchlist;

import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** {@code watchlist_items} (V10). Symbols are checked by {@link WatchlistService} first. */
@Repository
public class WatchlistRepository {

  private final JdbcTemplate jdbc;

  public WatchlistRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  /** The user's coins, in the order they were added. */
  public List<String> symbols(UUID userId) {
    return jdbc.queryForList(
        "SELECT symbol FROM watchlist_items WHERE user_id = ? ORDER BY created_at, symbol",
        String.class,
        userId);
  }

  /** Adds a coin; already there is fine. */
  public void add(UUID userId, String symbol) {
    jdbc.update(
        "INSERT INTO watchlist_items (user_id, symbol) VALUES (?, ?) ON CONFLICT DO NOTHING",
        userId,
        symbol);
  }

  /** Removes a coin; not there is fine. */
  public void remove(UUID userId, String symbol) {
    jdbc.update("DELETE FROM watchlist_items WHERE user_id = ? AND symbol = ?", userId, symbol);
  }
}
