package com.group6.horizon.demo;

import java.math.BigDecimal;
import java.util.List;

/**
 * The demo account's 30 days of activity, oldest first: two deposits, buys across 14 coins, sells
 * and three conversions. Each step is priced at that coin's CoinGecko close at the time, so the
 * portfolio history chart shows real market moves.
 */
final class DemoPlan {

  sealed interface Step permits Deposit, Buy, Sell, Convert {
    /** Days before today. */
    int daysAgo();

    /** Hour of the day, UTC. */
    int hour();
  }

  record Deposit(int daysAgo, int hour, BigDecimal amount) implements Step {}

  /** Spend {@code usd} on the coin. */
  record Buy(int daysAgo, int hour, String symbol, BigDecimal usd) implements Step {}

  /** Sell {@code share} (0 to 1) of what is held. */
  record Sell(int daysAgo, int hour, String symbol, BigDecimal share) implements Step {}

  /** Convert {@code share} (0 to 1) of what is held of {@code from} into {@code to}. */
  record Convert(int daysAgo, int hour, String from, String to, BigDecimal share) implements Step {}

  private DemoPlan() {}

  private static BigDecimal d(String v) {
    return new BigDecimal(v);
  }

  static final List<Step> STEPS =
      List.of(
          new Deposit(29, 13, d("7000.00")),
          new Buy(29, 14, "BTC", d("2000.00")),
          new Buy(29, 15, "ETH", d("1500.00")),
          new Buy(29, 16, "SOL", d("800.00")),
          new Buy(27, 15, "LINK", d("400.00")),
          new Buy(27, 16, "DOGE", d("300.00")),
          new Buy(25, 14, "ADA", d("350.00")),
          new Buy(25, 15, "XRP", d("500.00")),
          new Sell(22, 15, "SOL", d("0.30")),
          new Buy(22, 16, "AVAX", d("300.00")),
          new Buy(20, 14, "BTC", d("500.00")),
          new Convert(18, 15, "DOGE", "ETH", d("1")),
          new Deposit(16, 13, d("3000.00")),
          new Buy(16, 14, "SOL", d("600.00")),
          new Buy(16, 15, "DOT", d("250.00")),
          new Buy(16, 16, "LTC", d("300.00")),
          new Sell(13, 15, "XRP", d("0.50")),
          new Buy(13, 16, "SUI", d("350.00")),
          new Buy(11, 14, "NEAR", d("250.00")),
          new Buy(11, 15, "BTC", d("700.00")),
          new Convert(9, 15, "ADA", "BTC", d("0.50")),
          new Sell(7, 14, "ETH", d("0.20")),
          new Buy(7, 15, "LINK", d("300.00")),
          new Buy(5, 14, "AVAX", d("250.00")),
          new Buy(5, 15, "XLM", d("200.00")),
          new Sell(3, 14, "BTC", d("0.10")),
          new Buy(3, 15, "UNI", d("200.00")),
          new Convert(1, 14, "LINK", "SOL", d("0.40")),
          new Buy(1, 15, "ETH", d("400.00")));
}
