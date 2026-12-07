package com.group6.horizon.market;

import com.group6.horizon.market.CoinGeckoClient.MarketRow;
import java.math.BigDecimal;
import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * The last good CoinGecko price list, saved in {@code price_snapshots} (V7) so it outlives a
 * restart (NFR-05, TC026). One row per coin, overwritten on every successful fetch.
 */
@Component
public class PriceSnapshotStore {

  /** Saved rows and when they were fetched (the oldest row's time, if they differ). */
  public record Saved(List<MarketRow> rows, Instant fetchedAt) {}

  private final JdbcTemplate jdbc;

  public PriceSnapshotStore(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public void save(List<MarketRow> rows, Instant fetchedAt) {
    Timestamp at = Timestamp.from(fetchedAt);
    for (MarketRow r : rows) {
      if (r.price() == null || r.price().signum() <= 0) {
        continue;
      }
      jdbc.update(
          connection -> {
            var ps =
                connection.prepareStatement(
                    """
                    INSERT INTO price_snapshots (coin_id, name, image_url, price,
                        change_24h_percent, market_cap, volume_24h, high_24h, low_24h,
                        sparkline_7d, fetched_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    ON CONFLICT (coin_id) DO UPDATE SET
                        name = EXCLUDED.name, image_url = EXCLUDED.image_url,
                        price = EXCLUDED.price,
                        change_24h_percent = EXCLUDED.change_24h_percent,
                        market_cap = EXCLUDED.market_cap, volume_24h = EXCLUDED.volume_24h,
                        high_24h = EXCLUDED.high_24h, low_24h = EXCLUDED.low_24h,
                        sparkline_7d = EXCLUDED.sparkline_7d, fetched_at = EXCLUDED.fetched_at
                    """);
            ps.setString(1, r.id());
            ps.setString(2, r.name() == null ? r.id() : r.name());
            ps.setString(3, r.imageUrl());
            ps.setBigDecimal(4, r.price());
            ps.setBigDecimal(5, r.change24hPercent());
            ps.setBigDecimal(6, r.marketCap());
            ps.setBigDecimal(7, r.volume24h());
            ps.setBigDecimal(8, r.high24h());
            ps.setBigDecimal(9, r.low24h());
            List<BigDecimal> spark = r.sparkline7d() == null ? List.of() : r.sparkline7d();
            ps.setArray(10, connection.createArrayOf("numeric", spark.toArray()));
            ps.setTimestamp(11, at);
            return ps;
          });
    }
  }

  public Optional<Saved> load() {
    List<Row> rows =
        jdbc.query(
            "SELECT * FROM price_snapshots ORDER BY coin_id",
            (rs, i) -> new Row(toMarketRow(rs), rs.getTimestamp("fetched_at").toInstant()));
    if (rows.isEmpty()) {
      return Optional.empty();
    }
    Instant oldest = rows.stream().map(Row::fetchedAt).min(Instant::compareTo).orElseThrow();
    return Optional.of(new Saved(rows.stream().map(Row::row).toList(), oldest));
  }

  private record Row(MarketRow row, Instant fetchedAt) {}

  private static MarketRow toMarketRow(ResultSet rs) throws SQLException {
    Array spark = rs.getArray("sparkline_7d");
    List<BigDecimal> points =
        spark == null
            ? List.of()
            : Arrays.stream((Object[]) spark.getArray()).map(p -> (BigDecimal) p).toList();
    return new MarketRow(
        rs.getString("coin_id"),
        rs.getString("name"),
        rs.getString("image_url"),
        rs.getBigDecimal("price"),
        rs.getBigDecimal("change_24h_percent"),
        rs.getBigDecimal("market_cap"),
        rs.getBigDecimal("volume_24h"),
        rs.getBigDecimal("high_24h"),
        rs.getBigDecimal("low_24h"),
        points);
  }
}
