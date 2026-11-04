package com.group6.horizon.market;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * The coins Horizon lists, in display order. Prices for all of them come from one batched CoinGecko
 * call, so the list stays short. {@code mockPrice} seeds the offline fallback only (NFR-05).
 */
public enum TrackedAsset {
  BTC("bitcoin", "Bitcoin", "67250.00"),
  ETH("ethereum", "Ethereum", "3420.00"),
  SOL("solana", "Solana", "168.40"),
  XRP("ripple", "XRP", "0.5820"),
  BNB("binancecoin", "BNB", "585.10"),
  DOGE("dogecoin", "Dogecoin", "0.1420"),
  ADA("cardano", "Cardano", "0.4510"),
  AVAX("avalanche-2", "Avalanche", "34.60"),
  LINK("chainlink", "Chainlink", "14.85"),
  LTC("litecoin", "Litecoin", "82.30");

  private final String coinGeckoId;
  private final String displayName;
  private final String mockPrice;

  TrackedAsset(String coinGeckoId, String displayName, String mockPrice) {
    this.coinGeckoId = coinGeckoId;
    this.displayName = displayName;
    this.mockPrice = mockPrice;
  }

  public String coinGeckoId() {
    return coinGeckoId;
  }

  public String displayName() {
    return displayName;
  }

  String mockPrice() {
    return mockPrice;
  }

  /** Case-insensitive ticker lookup; empty for anything Horizon does not list. */
  public static Optional<TrackedAsset> fromSymbol(String symbol) {
    if (symbol == null) {
      return Optional.empty();
    }
    String upper = symbol.trim().toUpperCase(Locale.ROOT);
    return Arrays.stream(values()).filter(a -> a.name().equals(upper)).findFirst();
  }

  static Optional<TrackedAsset> fromCoinGeckoId(String id) {
    return Arrays.stream(values()).filter(a -> a.coinGeckoId.equals(id)).findFirst();
  }

  static List<String> coinGeckoIds() {
    return Arrays.stream(values()).map(TrackedAsset::coinGeckoId).toList();
  }
}
