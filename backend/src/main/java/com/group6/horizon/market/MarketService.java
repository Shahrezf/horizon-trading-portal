package com.group6.horizon.market;

import com.group6.horizon.common.ApiException;
import com.group6.horizon.common.ErrorCode;
import com.group6.horizon.market.CoinGeckoClient.CandleRow;
import com.group6.horizon.market.CoinGeckoClient.CoinGeckoException;
import com.group6.horizon.market.CoinGeckoClient.MarketRow;
import com.group6.horizon.market.CoinGeckoClient.PriceRow;
import com.group6.horizon.market.dto.AssetDetail;
import com.group6.horizon.market.dto.AssetList;
import com.group6.horizon.market.dto.AssetQuote;
import com.group6.horizon.market.dto.Candle;
import com.group6.horizon.market.dto.Freshness;
import com.group6.horizon.market.dto.FxRate;
import com.group6.horizon.market.dto.OhlcSeries;
import com.group6.horizon.market.dto.PricePoint;
import com.group6.horizon.market.dto.PriceSeries;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Market data for every user from one shared cache (FR-05, NFR-05). CoinGecko is called at most
 * once per TTL for prices, and once per TTL per coin and range for candles, never per user. When a
 * call fails the last good data is served as {@code cache}; with nothing cached (e.g. after a
 * restart), the prices saved in {@code price_snapshots} as {@code snapshot}; with none saved,
 * {@code mock}. Data older than {@code stale-after} is flagged stale, and mock data always is.
 */
@Service
public class MarketService {

  /** Ranges the asset chart offers (docs/openapi.yaml getAssetOhlc). */
  public static final Set<Integer> OHLC_DAYS = Set.of(1, 7, 30, 90);

  /** CoinGecko sends 168 hourly points; every 4th is plenty for a small trend chart. */
  private static final int SPARKLINE_STEP = 4;

  private static final Logger log = LoggerFactory.getLogger(MarketService.class);

  private final CoinGeckoClient client;
  private final CoinGeckoProperties props;
  private final Clock clock;
  private final PriceSnapshotStore snapshots;
  private final CachedSource<List<MarketRow>> markets;
  private final CachedSource<BigDecimal> usdToCad;
  private final Map<String, CachedSource<List<CandleRow>>> ohlc = new ConcurrentHashMap<>();
  private final Map<String, CachedSource<List<PriceRow>>> series = new ConcurrentHashMap<>();

  public MarketService(
      CoinGeckoClient client,
      CoinGeckoProperties props,
      Clock clock,
      PriceSnapshotStore snapshots) {
    this.client = client;
    this.props = props;
    this.clock = clock;
    this.snapshots = snapshots;
    this.markets = new CachedSource<>("prices", props.marketsTtl());
    this.usdToCad = new CachedSource<>("exchange rate", props.marketsTtl());
  }

  public AssetList listAssets() {
    Result<List<MarketRow>> r = loadMarkets();
    List<AssetQuote> quotes = new ArrayList<>();
    for (TrackedAsset asset : TrackedAsset.values()) {
      find(r.value(), asset).ifPresent(row -> quotes.add(quote(asset, row)));
    }
    return new AssetList(quotes, r.freshness());
  }

  public AssetDetail getAsset(String symbol) {
    TrackedAsset asset = tracked(symbol);
    Result<List<MarketRow>> r = loadMarkets();
    MarketRow row = find(r.value(), asset).orElseThrow(() -> unknown(symbol));
    AssetQuote q = quote(asset, row);
    return new AssetDetail(
        q.symbol(),
        q.name(),
        q.price(),
        q.change24hPercent(),
        q.imageUrl(),
        q.sparkline(),
        Decimals.money(row.marketCap()),
        Decimals.money(row.volume24h()),
        Decimals.price(orPrice(row.high24h(), row)),
        Decimals.price(orPrice(row.low24h(), row)),
        r.freshness());
  }

  /**
   * The price a trade fills at (FR-06): the same shared, cached price the market pages show,
   * rounded the way they show it, so the order review and the receipt match the screen. The caller
   * refuses to trade when {@code freshness.stale()} (TC012, TC026).
   */
  public TradeQuote tradeQuote(String symbol) {
    TrackedAsset asset = tracked(symbol);
    Result<List<MarketRow>> r = loadMarkets();
    MarketRow row = find(r.value(), asset).orElseThrow(() -> unknown(symbol));
    return new TradeQuote(asset, new BigDecimal(Decimals.price(row.price())), r.freshness());
  }

  /**
   * Two coins' prices from the same price list, for a conversion (F8): both legs fill at one
   * snapshot with one freshness.
   */
  public List<TradeQuote> tradeQuotes(String first, String second) {
    TrackedAsset a = tracked(first);
    TrackedAsset b = tracked(second);
    Result<List<MarketRow>> r = loadMarkets();
    return List.of(a, b).stream()
        .map(
            asset -> {
              MarketRow row = find(r.value(), asset).orElseThrow(() -> unknown(asset.name()));
              return new TradeQuote(
                  asset, new BigDecimal(Decimals.price(row.price())), r.freshness());
            })
        .toList();
  }

  /**
   * The USD to CAD rate (G9), cached like the prices. With nothing fetched yet and CoinGecko down,
   * a fixed sample rate flagged {@code mock}, so CAD can still be shown, clearly marked.
   */
  public FxRate fxRate() {
    Result<BigDecimal> r = loadUsdToCad();
    return new FxRate("USD", "CAD", Fx.rate(r.value()), r.freshness());
  }

  /**
   * The rate an amount typed in CAD is converted at (G9). Like {@link #tradeQuote}, a stale or
   * sample rate is refused rather than used for money.
   */
  public BigDecimal tradeUsdToCad() {
    Result<BigDecimal> r = loadUsdToCad();
    if (r.freshness().stale() || "mock".equals(r.freshness().source())) {
      throw new ApiException(
          HttpStatus.CONFLICT,
          ErrorCode.FX_RATE_STALE,
          "The USD to CAD rate is out of date, so amounts in CAD are paused. Try again in a few"
              + " minutes, or switch to USD in Settings.");
    }
    return r.value();
  }

  private Result<BigDecimal> loadUsdToCad() {
    return usdToCad.get(
        client::usdToCad, rate -> {}, Optional::empty, () -> MockMarketData.USD_TO_CAD);
  }

  public OhlcSeries getOhlc(String symbol, int days) {
    TrackedAsset asset = tracked(symbol);
    if (!OHLC_DAYS.contains(days)) {
      throw new ApiException(
          HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_FAILED, "days must be 1, 7, 30 or 90.");
    }
    Result<List<CandleRow>> r = loadOhlc(asset, days);
    List<Candle> candles =
        r.value().stream()
            .map(
                c ->
                    new Candle(
                        c.time() / 1000,
                        Decimals.price(c.open()),
                        Decimals.price(c.high()),
                        Decimals.price(c.low()),
                        Decimals.price(c.close())))
            .toList();
    return new OhlcSeries(asset.name(), days, candles, r.freshness());
  }

  /**
   * About a point every 5 minutes over the last day, for the live chart (F7). Cached per coin for
   * {@code series-ttl}, with the same fallbacks as the candles.
   */
  public PriceSeries getSeries(String symbol, int days) {
    TrackedAsset asset = tracked(symbol);
    if (days != 1) {
      throw new ApiException(
          HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_FAILED, "days must be 1.");
    }
    CachedSource<List<PriceRow>> source =
        series.computeIfAbsent(
            asset.name() + ":" + days,
            key -> new CachedSource<>("series " + key, props.seriesTtl()));
    Result<List<PriceRow>> r =
        source.get(
            () -> client.marketChart(asset.coinGeckoId(), days),
            rows -> {},
            Optional::empty,
            () -> MockMarketData.series(asset, clock.instant()));
    List<PricePoint> points =
        r.value().stream()
            .map(p -> new PricePoint(p.time() / 1000, Decimals.price(p.price())))
            .toList();
    return new PriceSeries(asset.name(), days, points, r.freshness());
  }

  /**
   * Every listed coin's current price, rounded as the market pages show it, with one freshness for
   * the lot. For valuing a portfolio (FR-04).
   */
  public PriceBoard prices() {
    Result<List<MarketRow>> r = loadMarkets();
    Map<TrackedAsset, BigDecimal> prices = new EnumMap<>(TrackedAsset.class);
    for (TrackedAsset asset : TrackedAsset.values()) {
      find(r.value(), asset)
          .ifPresent(row -> prices.put(asset, new BigDecimal(Decimals.price(row.price()))));
    }
    return new PriceBoard(prices, r.freshness());
  }

  /**
   * Closing prices over the last {@code days} (1, 7, 30 or 90), keyed by candle time, from the same
   * shared candle cache as the charts. For portfolio history.
   */
  public NavigableMap<Instant, BigDecimal> closes(TrackedAsset asset, int days) {
    NavigableMap<Instant, BigDecimal> closes = new TreeMap<>();
    for (CandleRow c : loadOhlc(asset, days).value()) {
      closes.put(Instant.ofEpochMilli(c.time()), new BigDecimal(Decimals.price(c.close())));
    }
    return closes;
  }

  private Result<List<CandleRow>> loadOhlc(TrackedAsset asset, int days) {
    CachedSource<List<CandleRow>> source =
        ohlc.computeIfAbsent(
            asset.name() + ":" + days,
            key -> new CachedSource<>("candles " + key, props.ohlcTtl()));
    return source.get(
        () -> client.ohlc(asset.coinGeckoId(), days),
        rows -> {},
        Optional::empty,
        () -> MockMarketData.ohlc(asset, days, clock.instant()));
  }

  private Result<List<MarketRow>> loadMarkets() {
    return markets.get(
        () -> client.markets(TrackedAsset.coinGeckoIds()),
        this::saveSnapshot,
        () -> snapshots.load().map(s -> new Timed<>(s.rows(), s.fetchedAt())),
        MockMarketData::markets);
  }

  private static BigDecimal orPrice(BigDecimal value, MarketRow row) {
    return value != null ? value : row.price();
  }

  private static TrackedAsset tracked(String symbol) {
    return TrackedAsset.fromSymbol(symbol).orElseThrow(() -> unknown(symbol));
  }

  private static ApiException unknown(String symbol) {
    return new ApiException(
        HttpStatus.NOT_FOUND, ErrorCode.UNKNOWN_ASSET, "Horizon does not list that coin.");
  }

  private static Optional<MarketRow> find(List<MarketRow> rows, TrackedAsset asset) {
    return rows.stream()
        .filter(row -> TrackedAsset.fromCoinGeckoId(row.id()).orElse(null) == asset)
        .findFirst();
  }

  private static AssetQuote quote(TrackedAsset asset, MarketRow row) {
    List<BigDecimal> points = row.sparkline7d() == null ? List.of() : row.sparkline7d();
    List<String> spark = new ArrayList<>();
    for (int i = 0; i < points.size(); i += SPARKLINE_STEP) {
      spark.add(Decimals.price(points.get(i)));
    }
    if (!points.isEmpty() && (points.size() - 1) % SPARKLINE_STEP != 0) {
      spark.add(Decimals.price(points.get(points.size() - 1)));
    }
    return new AssetQuote(
        asset.name(),
        asset.displayName(),
        Decimals.price(row.price()),
        Decimals.percent(row.change24hPercent()),
        row.imageUrl(),
        spark,
        Decimals.money(row.marketCap()));
  }

  /** Keeps the last good price list in the database; a failure here never fails the request. */
  private void saveSnapshot(List<MarketRow> rows) {
    try {
      snapshots.save(rows, clock.instant());
    } catch (RuntimeException e) {
      log.warn("Could not save price snapshot: {}", e.getMessage());
    }
  }

  record Result<T>(T value, Freshness freshness) {}

  /** Data saved earlier, with when it was fetched. */
  record Timed<T>(T value, Instant asOf) {}

  /**
   * One cached CoinGecko response. Synchronized so concurrent requests share a single upstream call
   * instead of stampeding it. After a failure, CoinGecko is left alone for retry-after-failure.
   */
  private final class CachedSource<T> {
    private final String label;
    private final Duration ttl;
    private T value;
    private Instant fetchedAt;
    private Instant failedAt;

    CachedSource(String label, Duration ttl) {
      this.label = label;
      this.ttl = ttl;
    }

    synchronized Result<T> get(
        Supplier<T> fetch,
        Consumer<T> onFetched,
        Supplier<Optional<Timed<T>>> saved,
        Supplier<T> mock) {
      Instant now = clock.instant();
      if (value != null && !olderThan(fetchedAt, ttl, now)) {
        return new Result<>(value, freshness("live", fetchedAt, now));
      }
      boolean backingOff = failedAt != null && !olderThan(failedAt, props.retryAfterFailure(), now);
      if (!backingOff) {
        try {
          T fetched = fetch.get();
          value = fetched;
          fetchedAt = now;
          failedAt = null;
          onFetched.accept(fetched);
          return new Result<>(fetched, freshness("live", now, now));
        } catch (CoinGeckoException e) {
          failedAt = now;
          log.warn("CoinGecko {} unavailable, serving fallback: {}", label, e.getMessage());
        }
      }
      if (value != null) {
        return new Result<>(value, freshness("cache", fetchedAt, now));
      }
      Optional<Timed<T>> snapshot = loadSaved(saved);
      if (snapshot.isPresent()) {
        return new Result<>(
            snapshot.get().value(), freshness("snapshot", snapshot.get().asOf(), now));
      }
      return new Result<>(mock.get(), new Freshness(true, "mock", now));
    }

    private Optional<Timed<T>> loadSaved(Supplier<Optional<Timed<T>>> saved) {
      try {
        return saved.get();
      } catch (RuntimeException e) {
        log.warn("Could not read saved {}: {}", label, e.getMessage());
        return Optional.empty();
      }
    }

    private Freshness freshness(String source, Instant asOf, Instant now) {
      return new Freshness(olderThan(asOf, props.staleAfter(), now), source, asOf);
    }
  }

  private static boolean olderThan(Instant then, Duration age, Instant now) {
    return then.plus(age).isBefore(now);
  }
}
