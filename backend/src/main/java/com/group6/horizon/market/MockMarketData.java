package com.group6.horizon.market;

import com.group6.horizon.market.CoinGeckoClient.CandleRow;
import com.group6.horizon.market.CoinGeckoClient.MarketRow;
import com.group6.horizon.market.CoinGeckoClient.PriceRow;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Last-resort data when CoinGecko is unreachable and nothing is cached (NFR-05). Deterministic per
 * coin, so the UI looks the same on every reload, and always served with {@code stale: true} and
 * {@code source: mock}. Integer basis-point steps keep it free of floating point.
 */
final class MockMarketData {

  /** A sample USD to CAD rate, shown (as mock) only when CoinGecko has never answered. */
  static final java.math.BigDecimal USD_TO_CAD = new java.math.BigDecimal("1.380000");

  private static final MathContext MC = MathContext.DECIMAL64;
  private static final BigDecimal BP = BigDecimal.valueOf(10_000);

  private MockMarketData() {}

  static List<MarketRow> markets() {
    List<MarketRow> rows = new ArrayList<>();
    for (TrackedAsset a : TrackedAsset.values()) {
      List<BigDecimal> spark = walk(a, 168, 120);
      BigDecimal last = spark.get(spark.size() - 1);
      BigDecimal dayAgo = spark.get(spark.size() - 25);
      BigDecimal change =
          last.subtract(dayAgo)
              .multiply(BigDecimal.valueOf(100))
              .divide(dayAgo, 4, RoundingMode.HALF_UP);
      List<BigDecimal> lastDay = spark.subList(spark.size() - 25, spark.size());
      rows.add(
          new MarketRow(
              a.coinGeckoId(),
              a.displayName(),
              null,
              last,
              change,
              last.multiply(BigDecimal.valueOf(19_000_000L), MC),
              last.multiply(BigDecimal.valueOf(400_000L), MC),
              lastDay.stream().max(BigDecimal::compareTo).orElse(last),
              lastDay.stream().min(BigDecimal::compareTo).orElse(last),
              spark));
    }
    return rows;
  }

  /** A day of prices for the live chart (F7): the mock 1-day candles' closes. */
  static List<PriceRow> series(TrackedAsset asset, Instant now) {
    return ohlc(asset, 1, now).stream().map(c -> new PriceRow(c.time(), c.close())).toList();
  }

  static List<CandleRow> ohlc(TrackedAsset asset, int days, Instant now) {
    Duration step =
        switch (days) {
          case 1 -> Duration.ofMinutes(30);
          case 90 -> Duration.ofDays(4);
          default -> Duration.ofHours(4);
        };
    int count = (int) (Duration.ofDays(days).toMinutes() / step.toMinutes());
    List<BigDecimal> closes = walk(asset, count + 1, days == 1 ? 60 : 250);
    long end = now.getEpochSecond() / step.toSeconds() * step.toSeconds();
    List<CandleRow> candles = new ArrayList<>();
    for (int i = 1; i <= count; i++) {
      BigDecimal open = closes.get(i - 1);
      BigDecimal close = closes.get(i);
      BigDecimal wick = open.max(close).multiply(new BigDecimal("0.004"), MC);
      long time = (end - (long) (count - i) * step.toSeconds()) * 1000;
      candles.add(
          new CandleRow(
              time, open, open.max(close).add(wick), open.min(close).subtract(wick), close));
    }
    return candles;
  }

  /** A seeded random walk of {@code points} prices that ends at the coin's mock price. */
  private static List<BigDecimal> walk(TrackedAsset asset, int points, int maxStepBp) {
    Random random = new Random(asset.name().hashCode() * 31L + points);
    List<BigDecimal> backwards = new ArrayList<>(points);
    BigDecimal p = new BigDecimal(asset.mockPrice());
    backwards.add(p);
    for (int i = 1; i < points; i++) {
      int bp = random.nextInt(2 * maxStepBp + 1) - maxStepBp;
      p = p.multiply(BP.add(BigDecimal.valueOf(bp))).divide(BP, MC);
      backwards.add(p);
    }
    List<BigDecimal> forwards = new ArrayList<>(backwards);
    java.util.Collections.reverse(forwards);
    return forwards;
  }
}
