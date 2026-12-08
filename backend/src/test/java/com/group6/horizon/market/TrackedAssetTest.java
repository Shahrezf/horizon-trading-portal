package com.group6.horizon.market;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

/** The fixed coin list (F6). */
class TrackedAssetTest {

  @Test
  void listsThirtyCoinsWithUniqueTickersAndCoinGeckoIds() {
    assertThat(TrackedAsset.values()).hasSize(30);
    assertThat(TrackedAsset.coinGeckoIds()).doesNotHaveDuplicates().hasSize(30);
    assertThat(TrackedAsset.values()[0]).isEqualTo(TrackedAsset.BTC);
  }

  @Test
  void tickersFitTheApiPatternAndLookUpEitherCase() {
    for (TrackedAsset a : TrackedAsset.values()) {
      assertThat(a.name()).matches("^[A-Z0-9]{2,10}$");
      assertThat(TrackedAsset.fromSymbol(a.name().toLowerCase())).contains(a);
      assertThat(TrackedAsset.fromCoinGeckoId(a.coinGeckoId())).contains(a);
    }
  }

  @Test
  void everyMockPriceIsPositiveWithAtMostEightPlaces() {
    Arrays.stream(TrackedAsset.values())
        .map(a -> new BigDecimal(a.mockPrice()))
        .forEach(
            p -> {
              assertThat(p).isPositive();
              assertThat(p.scale()).isLessThanOrEqualTo(8);
            });
  }

  @Test
  void stablecoinsAreNotListed() {
    assertThat(Arrays.stream(TrackedAsset.values()).map(Enum::name))
        .doesNotContain("USDT", "USDC", "DAI", "USDE", "WBTC", "STETH");
  }
}
