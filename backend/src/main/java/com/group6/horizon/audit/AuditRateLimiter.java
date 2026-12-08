package com.group6.horizon.audit;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Sliding-window limits counted from {@code audit_log} rows (F3, F4, F5, NFR-09). Every attempt
 * worth limiting is audited anyway, so the audit trail is the counter: no extra table, and the
 * count survives restarts and is shared by every backend instance.
 */
@Service
public class AuditRateLimiter {

  /** What a row is counted by. The SQL is fixed here, never built from input. */
  public enum Key {
    EMAIL("detail ->> 'email'"),
    IP("ip"),
    USER("user_id::text");

    private final String column;

    Key(String column) {
      this.column = column;
    }
  }

  private final NamedParameterJdbcTemplate jdbc;
  private final Clock clock;

  public AuditRateLimiter(NamedParameterJdbcTemplate jdbc, Clock clock) {
    this.jdbc = jdbc;
    this.clock = clock;
  }

  /**
   * Empty while fewer than {@code max} {@code event} rows for {@code value} were written in the
   * last {@code window}. Otherwise how long until the oldest of the newest {@code max} rows leaves
   * the window, which is when the next attempt is allowed. A null or blank value is never limited.
   */
  public Optional<Duration> retryAfter(
      AuditEvent event, Key key, String value, int max, Duration window) {
    if (value == null || value.isBlank() || max <= 0) {
      return Optional.empty();
    }
    Instant now = clock.instant();
    String sql =
        "SELECT created_at FROM audit_log WHERE event_type = :event AND "
            + key.column
            + " = :value AND created_at > :since ORDER BY created_at DESC OFFSET :skip LIMIT 1";
    MapSqlParameterSource params =
        new MapSqlParameterSource()
            .addValue("event", event.name())
            .addValue("value", value)
            .addValue("since", OffsetDateTime.ofInstant(now.minus(window), ZoneOffset.UTC))
            .addValue("skip", max - 1);
    List<OffsetDateTime> nth =
        jdbc.query(sql, params, (rs, i) -> rs.getObject(1, OffsetDateTime.class));
    if (nth.isEmpty()) {
      return Optional.empty();
    }
    Duration wait = Duration.between(now, nth.get(0).toInstant().plus(window));
    return Optional.of(wait.compareTo(Duration.ofSeconds(1)) < 0 ? Duration.ofSeconds(1) : wait);
  }
}
