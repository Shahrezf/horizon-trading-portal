package com.group6.horizon.market;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * The 30 coins Horizon lists (F6), in display order: CoinGecko's largest by market cap on Dec 7,
 * 2026, leaving out stablecoins, gold and fund tokens, exchange IOU tokens and coins priced below
 * $0.0001 (8 price decimals would lose their precision). A fixed list, not a live "top 30", so a
 * coin someone holds can never drop out and become unsellable. Prices for all of them come from one
 * batched CoinGecko call (up to 250 ids), so 30 cost the same quota as 10. {@code mockPrice} seeds
 * the offline fallback only (NFR-05).
 */
public enum TrackedAsset {
  BTC("bitcoin", "Bitcoin", "67250.00"),
  ETH("ethereum", "Ethereum", "3420.00"),
  BNB("binancecoin", "BNB", "585.10"),
  XRP("ripple", "XRP", "0.5820"),
  SOL("solana", "Solana", "168.40"),
  TRX("tron", "TRON", "0.2655"),
  HYPE("hyperliquid", "Hyperliquid", "57.97"),
  ZEC("zcash", "Zcash", "758.40"),
  DOGE("dogecoin", "Dogecoin", "0.1420"),
  XMR("monero", "Monero", "324.13"),
  LINK("chainlink", "Chainlink", "14.85"),
  ADA("cardano", "Cardano", "0.4510"),
  XLM("stellar", "Stellar", "0.1227"),
  NEAR("near", "NEAR Protocol", "2.90"),
  BCH("bitcoin-cash", "Bitcoin Cash", "183.76"),
  LTC("litecoin", "Litecoin", "82.30"),
  AVAX("avalanche-2", "Avalanche", "34.60"),
  SUI("sui", "Sui", "0.5908"),
  UNI("uniswap", "Uniswap", "3.90"),
  HBAR("hedera-hashgraph", "Hedera", "0.0486"),
  CRO("crypto-com-chain", "Cronos", "0.0348"),
  TAO("bittensor", "Bittensor", "152.08"),
  QNT("quant-network", "Quant", "119.19"),
  OKB("okb", "OKB", "75.45"),
  AAVE("aave", "Aave", "85.25"),
  ENA("ethena", "Ethena", "0.0889"),
  ONDO("ondo-finance", "Ondo", "0.2235"),
  ICP("internet-computer", "Internet Computer", "1.63"),
  DOT("polkadot", "Polkadot", "0.5275"),
  ETC("ethereum-classic", "Ethereum Classic", "4.75");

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
