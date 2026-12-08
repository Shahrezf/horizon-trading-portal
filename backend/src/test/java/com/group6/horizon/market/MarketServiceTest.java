package com.group6.horizon.market;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.group6.horizon.common.ApiException;
import com.group6.horizon.common.ErrorCode;
import com.group6.horizon.market.CoinGeckoClient.CandleRow;
import com.group6.horizon.market.CoinGeckoClient.CoinGeckoException;
import com.group6.horizon.market.CoinGeckoClient.MarketRow;
import com.group6.horizon.market.CoinGeckoClient.PriceRow;
import com.group6.horizon.market.dto.AssetDetail;
import com.group6.horizon.market.dto.AssetList;
import com.group6.horizon.market.dto.FxRate;
import com.group6.horizon.market.dto.OhlcSeries;
import com.group6.horizon.market.dto.PriceSeries;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Cache, fallback and formatting rules for market data (FR-05, NFR-05), without HTTP. */
class MarketServiceTest {

  private static final Instant T0 = Instant.parse("2026-11-03T12:00:00Z");

  private final CoinGeckoClient client = mock(CoinGeckoClient.class);
  private final MutableClock clock = new MutableClock(T0);
  private final CoinGeckoProperties props =
      new CoinGeckoProperties(
          "http://unused",
          null,
          "x-cg-demo-api-key",
          Duration.ofMinutes(2),
          Duration.ofMinutes(10),
          Duration.ofMinutes(3),
          Duration.ofMinutes(10),
          Duration.ofSeconds(30),
          Duration.ofSeconds(5));
  private final PriceSnapshotStore snapshots = mock(PriceSnapshotStore.class);
  private final MarketService service = new MarketService(client, props, clock, snapshots);

  @Test
  void pricesAreFetchedOnceAndSharedWithinTheTtl() {
    when(client.markets(anyList())).thenReturn(List.of(btc("65012.34")));

    service.listAssets();
    clock.advance(Duration.ofSeconds(90));
    AssetList second = service.listAssets();

    verify(client, times(1)).markets(anyList());
    assertThat(second.freshness().source()).isEqualTo("live");
    assertThat(second.freshness().stale()).isFalse();
    assertThat(second.freshness().asOf()).isEqualTo(T0);
  }

  @Test
  void pricesAreRefetchedAfterTheTtl() {
    when(client.markets(anyList())).thenReturn(List.of(btc("65012.34")));

    service.listAssets();
    clock.advance(Duration.ofMinutes(3));
    service.listAssets();

    verify(client, times(2)).markets(anyList());
  }

  @Test
  void failedRefreshServesTheLastGoodPricesFromCache() {
    when(client.markets(anyList()))
        .thenReturn(List.of(btc("65012.34")))
        .thenThrow(new CoinGeckoException("429", null));

    service.listAssets();
    clock.advance(Duration.ofMinutes(3));
    AssetList list = service.listAssets();

    assertThat(list.freshness().source()).isEqualTo("cache");
    assertThat(list.freshness().stale()).isFalse();
    assertThat(list.assets()).extracting("price").containsExactly("65012.34");
  }

  @Test
  void cachedPricesBecomeStaleAfterStaleAfter() {
    // TC026: an old price is flagged so the UI shows the badge and trading is refused
    when(client.markets(anyList()))
        .thenReturn(List.of(btc("65012.34")))
        .thenThrow(new CoinGeckoException("429", null));

    service.listAssets();
    clock.advance(Duration.ofMinutes(11));
    AssetList list = service.listAssets();

    assertThat(list.freshness().source()).isEqualTo("cache");
    assertThat(list.freshness().stale()).isTrue();
  }

  @Test
  void withNothingCachedAFailureServesStaleMockDataForEveryCoin() {
    when(client.markets(anyList())).thenThrow(new CoinGeckoException("down", null));

    AssetList list = service.listAssets();

    assertThat(list.freshness().source()).isEqualTo("mock");
    assertThat(list.freshness().stale()).isTrue();
    assertThat(list.assets()).hasSize(TrackedAsset.values().length);
    assertThat(list.assets().get(0).symbol()).isEqualTo("BTC");
    assertThat(list.assets().get(0).price()).isEqualTo("67250.00");
  }

  @Test
  void afterAFailureCoinGeckoIsNotCalledAgainUntilTheBackoffPasses() {
    when(client.markets(anyList())).thenThrow(new CoinGeckoException("429", null));

    service.listAssets();
    clock.advance(Duration.ofSeconds(10));
    service.listAssets();
    verify(client, times(1)).markets(anyList());

    clock.advance(Duration.ofSeconds(30));
    service.listAssets();
    verify(client, times(2)).markets(anyList());
  }

  @Test
  void decimalsAreFormattedAsTheContractSays() {
    MarketRow ada =
        new MarketRow(
            "cardano",
            "Cardano",
            null,
            new BigDecimal("0.45120000"),
            new BigDecimal("-0.8"),
            new BigDecimal("16000000000.5"),
            null,
            null,
            null,
            List.of());
    when(client.markets(anyList())).thenReturn(List.of(ada));

    AssetDetail detail = service.getAsset("ada");

    assertThat(detail.price()).isEqualTo("0.4512");
    assertThat(detail.change24hPercent()).isEqualTo("-0.8000");
    assertThat(detail.marketCap()).isEqualTo("16000000000.50");
    assertThat(detail.volume24h()).isEqualTo("0.00");
    assertThat(detail.high24h()).isEqualTo("0.4512");
  }

  @Test
  void sparklineIsThinnedToEveryFourthPointPlusTheLatest() {
    List<BigDecimal> hourly = new ArrayList<>();
    for (int i = 0; i < 168; i++) {
      hourly.add(BigDecimal.valueOf(60_000 + i));
    }
    MarketRow row =
        new MarketRow(
            "bitcoin",
            "Bitcoin",
            null,
            new BigDecimal("60167"),
            BigDecimal.ONE,
            null,
            null,
            null,
            null,
            hourly);
    when(client.markets(anyList())).thenReturn(List.of(row));

    List<String> spark = service.listAssets().assets().get(0).sparkline();

    assertThat(spark).hasSize(43);
    assertThat(spark.get(0)).isEqualTo("60000.00");
    assertThat(spark.get(spark.size() - 1)).isEqualTo("60167.00");
  }

  @Test
  void unknownSymbolIs404UnknownAsset() {
    assertThatThrownBy(() -> service.getAsset("NOPE"))
        .isInstanceOf(ApiException.class)
        .extracting("code")
        .isEqualTo(ErrorCode.UNKNOWN_ASSET);
    verify(client, never()).markets(anyList());
  }

  @Test
  void unsupportedRangeIs400() {
    assertThatThrownBy(() -> service.getOhlc("BTC", 5))
        .isInstanceOf(ApiException.class)
        .extracting("code")
        .isEqualTo(ErrorCode.VALIDATION_FAILED);
    verify(client, never()).ohlc(anyString(), anyInt());
  }

  @Test
  void candlesUseUnixSecondsAndAreCachedPerCoinAndRange() {
    when(client.ohlc("bitcoin", 7))
        .thenReturn(
            List.of(
                new CandleRow(
                    1_767_225_600_000L,
                    new BigDecimal("65000"),
                    new BigDecimal("65500.5"),
                    new BigDecimal("64800"),
                    new BigDecimal("65100.123"))));

    OhlcSeries series = service.getOhlc("btc", 7);
    service.getOhlc("BTC", 7);

    verify(client, times(1)).ohlc("bitcoin", 7);
    assertThat(series.symbol()).isEqualTo("BTC");
    assertThat(series.candles().get(0).time()).isEqualTo(1_767_225_600L);
    assertThat(series.candles().get(0).close()).isEqualTo("65100.12");
  }

  @Test
  void seriesUsesUnixSecondsAndIsCachedPerCoin() {
    when(client.marketChart("bitcoin", 1))
        .thenReturn(
            List.of(
                new PriceRow(1_762_171_200_000L, new BigDecimal("65000.123456789")),
                new PriceRow(1_762_171_500_000L, new BigDecimal("65010"))));

    PriceSeries first = service.getSeries("btc", 1);
    clock.advance(Duration.ofMinutes(2));
    PriceSeries second = service.getSeries("BTC", 1);

    verify(client, times(1)).marketChart("bitcoin", 1);
    assertThat(first.symbol()).isEqualTo("BTC");
    assertThat(first.points()).extracting("time").containsExactly(1_762_171_200L, 1_762_171_500L);
    assertThat(first.points()).extracting("price").containsExactly("65000.12", "65010.00");
    assertThat(second.freshness().source()).isEqualTo("live");

    clock.advance(Duration.ofMinutes(2));
    service.getSeries("BTC", 1);
    verify(client, times(2)).marketChart("bitcoin", 1);
  }

  @Test
  void seriesOnlyOffersOneDay() {
    assertThatThrownBy(() -> service.getSeries("BTC", 7))
        .isInstanceOf(ApiException.class)
        .extracting("code")
        .isEqualTo(ErrorCode.VALIDATION_FAILED);
    verify(client, never()).marketChart(anyString(), anyInt());
  }

  @Test
  void seriesFallsBackToStaleMockDataWhenCoinGeckoIsDown() {
    when(client.marketChart(anyString(), anyInt())).thenThrow(new CoinGeckoException("down", null));

    PriceSeries series = service.getSeries("ETH", 1);

    assertThat(series.freshness().stale()).isTrue();
    assertThat(series.freshness().source()).isEqualTo("mock");
    assertThat(series.points()).hasSizeGreaterThan(40);
  }

  @Test
  void mockCandlesCoverTheWholeRange() {
    when(client.ohlc(anyString(), anyInt())).thenThrow(new CoinGeckoException("down", null));

    OhlcSeries series = service.getOhlc("ETH", 1);

    assertThat(series.freshness().source()).isEqualTo("mock");
    assertThat(series.candles()).hasSize(48);
    assertThat(series.candles().get(0).time()).isLessThan(series.candles().get(47).time());
  }

  @Test
  void eachSuccessfulFetchIsSavedAsASnapshot() {
    List<MarketRow> rows = List.of(btc("65012.34"));
    when(client.markets(anyList())).thenReturn(rows);

    service.listAssets();

    verify(snapshots).save(rows, T0);
  }

  @Test
  void withNothingCachedTheSavedSnapshotIsServedBeforeMockData() {
    // TC026: e.g. CoinGecko is down right after a restart
    when(client.markets(anyList())).thenThrow(new CoinGeckoException("429", null));
    Instant savedAt = T0.minus(Duration.ofMinutes(5));
    when(snapshots.load())
        .thenReturn(
            java.util.Optional.of(new PriceSnapshotStore.Saved(List.of(btc("64000.00")), savedAt)));

    AssetList list = service.listAssets();

    assertThat(list.assets()).hasSize(1);
    assertThat(list.assets().get(0).price()).isEqualTo("64000.00");
    assertThat(list.freshness().source()).isEqualTo("snapshot");
    assertThat(list.freshness().asOf()).isEqualTo(savedAt);
    assertThat(list.freshness().stale()).isFalse();
  }

  @Test
  void anOldSnapshotIsStaleSoTradingStaysPaused() {
    when(client.markets(anyList())).thenThrow(new CoinGeckoException("429", null));
    when(snapshots.load())
        .thenReturn(
            java.util.Optional.of(
                new PriceSnapshotStore.Saved(
                    List.of(btc("64000.00")), T0.minus(Duration.ofHours(3)))));

    TradeQuote quote = service.tradeQuote("BTC");

    assertThat(quote.freshness().source()).isEqualTo("snapshot");
    assertThat(quote.freshness().stale()).isTrue();
  }

  @Test
  void anUnreadableSnapshotFallsBackToMockData() {
    when(client.markets(anyList())).thenThrow(new CoinGeckoException("429", null));
    when(snapshots.load()).thenThrow(new IllegalStateException("database down"));

    assertThat(service.listAssets().freshness().source()).isEqualTo("mock");
  }

  @Test
  void priceBoardHasEveryListedCoinTheMarketsReturned() {
    when(client.markets(anyList())).thenReturn(List.of(btc("65012.3456")));

    PriceBoard board = service.prices();

    assertThat(board.prices()).containsOnlyKeys(TrackedAsset.BTC);
    assertThat(board.prices().get(TrackedAsset.BTC)).isEqualByComparingTo("65012.35");
    assertThat(board.freshness().source()).isEqualTo("live");
  }

  @Test
  void closesAreKeyedByCandleTime() {
    when(client.ohlc("bitcoin", 30))
        .thenReturn(
            List.of(
                new CandleRow(
                    1_000L, BigDecimal.ONE, BigDecimal.TEN, BigDecimal.ONE, new BigDecimal("5"))));

    assertThat(service.closes(TrackedAsset.BTC, 30))
        .containsEntry(Instant.ofEpochMilli(1_000L), new BigDecimal("5.00"));
  }

  @Test
  void theUsdToCadRateIsCachedLikePrices() {
    when(client.usdToCad()).thenReturn(new BigDecimal("1.385"));

    service.fxRate();
    clock.advance(Duration.ofSeconds(90));
    FxRate rate = service.fxRate();

    verify(client, times(1)).usdToCad();
    assertThat(rate.rate()).isEqualTo("1.385000");
    assertThat(rate.freshness().source()).isEqualTo("live");
    assertThat(service.tradeUsdToCad()).isEqualByComparingTo("1.385");
  }

  @Test
  void amountsInCadAreRefusedWithASampleRate() {
    when(client.usdToCad()).thenThrow(new CoinGeckoException("down", null));

    assertThat(service.fxRate().freshness().source()).isEqualTo("mock");
    assertThatThrownBy(() -> service.tradeUsdToCad())
        .isInstanceOfSatisfying(
            ApiException.class, e -> assertThat(e.getCode()).isEqualTo(ErrorCode.FX_RATE_STALE));
  }

  @Test
  void tradeQuoteIsTheDisplayedPriceWithItsFreshness() {
    when(client.markets(anyList())).thenReturn(List.of(btc("65012.3456")));

    TradeQuote quote = service.tradeQuote("btc");

    assertThat(quote.asset()).isEqualTo(TrackedAsset.BTC);
    assertThat(quote.price()).isEqualByComparingTo("65012.35");
    assertThat(quote.freshness().source()).isEqualTo("live");
    assertThat(quote.freshness().stale()).isFalse();
  }

  @Test
  void tradeQuoteFromMockDataIsStale() {
    when(client.markets(anyList())).thenThrow(new CoinGeckoException("429", null));

    assertThat(service.tradeQuote("ETH").freshness().stale()).isTrue();
  }

  private static MarketRow btc(String price) {
    return new MarketRow(
        "bitcoin",
        "Bitcoin",
        "https://example.test/btc.png",
        new BigDecimal(price),
        new BigDecimal("1.25"),
        null,
        null,
        null,
        null,
        List.of());
  }

  /** A clock the test moves forward by hand. */
  private static final class MutableClock extends Clock {
    private Instant now;

    MutableClock(Instant start) {
      this.now = start;
    }

    void advance(Duration d) {
      now = now.plus(d);
    }

    @Override
    public ZoneId getZone() {
      return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
      return this;
    }

    @Override
    public Instant instant() {
      return now;
    }
  }
}
