package com.group6.horizon.portfolio;

import com.group6.horizon.market.Decimals;
import com.group6.horizon.market.MarketService;
import com.group6.horizon.market.PriceBoard;
import com.group6.horizon.market.TrackedAsset;
import com.group6.horizon.market.dto.AssetQuote;
import com.group6.horizon.portfolio.dto.HoldingView;
import com.group6.horizon.portfolio.dto.PortfolioHistory;
import com.group6.horizon.portfolio.dto.PortfolioResponse;
import com.group6.horizon.trade.Holding;
import com.group6.horizon.trade.HoldingRepository;
import com.group6.horizon.trade.Side;
import com.group6.horizon.trade.Trade;
import com.group6.horizon.trade.TradeRepository;
import com.group6.horizon.wallet.Ledger;
import com.group6.horizon.wallet.LedgerEntry;
import com.group6.horizon.wallet.LedgerRepository;
import com.group6.horizon.watchlist.WatchlistService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The portfolio dashboard (FR-04, TC010): cash from Horizon's ledger plus holdings valued at the
 * shared, cached market prices, so it is one database read and no CoinGecko call per user.
 */
@Service
public class PortfolioService {

  /** Days of history on the performance chart. */
  /** Days of history for the Portfolio chart's 7D, 1M and 3M ranges (G6). */
  static final int HISTORY_DAYS = 90;

  /**
   * CoinGecko gives 4-hour candles for up to 30 days and 4-day candles for 90, so days inside the
   * last 30 are priced from the finer series and older days from the 90-day one.
   */
  static final int FINE_CLOSES_DAYS = 30;

  private final Ledger ledger;
  private final LedgerRepository ledgerEntries;
  private final HoldingRepository holdings;
  private final TradeRepository trades;
  private final MarketService market;
  private final WatchlistService watchlist;
  private final Clock clock;

  public PortfolioService(
      Ledger ledger,
      LedgerRepository ledgerEntries,
      HoldingRepository holdings,
      TradeRepository trades,
      MarketService market,
      WatchlistService watchlist,
      Clock clock) {
    this.ledger = ledger;
    this.ledgerEntries = ledgerEntries;
    this.holdings = holdings;
    this.trades = trades;
    this.market = market;
    this.watchlist = watchlist;
    this.clock = clock;
  }

  /** Cash and holdings are read in one snapshot, so a trade never shows up in only one of them. */
  @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
  public PortfolioResponse portfolio(UUID userId) {
    BigDecimal cash = ledger.cash(userId);
    List<Holding> held = holdings.findByUserIdOrderBySymbol(userId);
    PriceBoard board = market.prices();

    List<HoldingView> views = new ArrayList<>();
    BigDecimal holdingsValue = BigDecimal.ZERO;
    for (Holding h : held) {
      TrackedAsset asset = TrackedAsset.fromSymbol(h.getSymbol()).orElse(null);
      BigDecimal price = asset == null ? null : board.prices().get(asset);
      // A coin without a price right now is valued at what was paid, so totals stay sane
      BigDecimal shown = price != null ? price : h.getAverageCost();
      BigDecimal value = money(h.getQuantity().multiply(shown));
      BigDecimal cost = money(h.getQuantity().multiply(h.getAverageCost()));
      holdingsValue = holdingsValue.add(value);
      views.add(
          new HoldingView(
              h.getSymbol(),
              asset == null ? h.getSymbol() : asset.displayName(),
              h.getQuantity().setScale(8, RoundingMode.UNNECESSARY).toPlainString(),
              Decimals.price(shown),
              Decimals.money(value),
              Decimals.price(h.getAverageCost()),
              Decimals.money(value.subtract(cost))));
    }
    views.sort(
        Comparator.comparing((HoldingView v) -> new BigDecimal(v.value()))
            .reversed()
            .thenComparing(HoldingView::symbol));

    return new PortfolioResponse(
        Decimals.money(cash),
        Decimals.money(holdingsValue),
        Decimals.money(cash.add(holdingsValue)),
        views,
        watchlist(userId),
        board.freshness());
  }

  /**
   * The watchlist card's quotes (FR-09). The market list is only read when there is a watchlist.
   */
  private List<AssetQuote> watchlist(UUID userId) {
    List<String> symbols = watchlist.get(userId).symbols();
    if (symbols.isEmpty()) {
      return List.of();
    }
    Map<String, AssetQuote> quotes = new HashMap<>();
    market.listAssets().assets().forEach(q -> quotes.put(q.symbol(), q));
    // A coin with no quote right now is left out rather than shown without a price
    return symbols.stream().filter(quotes::containsKey).map(quotes::get).toList();
  }

  /**
   * Total value at the end of each day in {@code zone} (the user's time zone) for the last {@link
   * #HISTORY_DAYS} days, starting the day the wallet was first funded. Rebuilt from the ledger and
   * the trades, so it needs no stored snapshots: cash is the ledger up to that day, coins are the
   * trades up to that day, priced at that day's last close (today: the live price).
   */
  @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
  public PortfolioHistory history(UUID userId, ZoneId zone) {
    List<LedgerEntry> entries = ledgerEntries.findByUserIdOrderByCreatedAtAscIdAsc(userId);
    if (entries.isEmpty()) {
      return new PortfolioHistory(List.of());
    }
    List<Trade> fills = trades.findByUserIdOrderByExecutedAtAscIdAsc(userId);
    Instant now = clock.instant();
    LocalDate today = LocalDate.ofInstant(now, zone);
    LocalDate firstFunded = LocalDate.ofInstant(entries.get(0).getCreatedAt(), zone);
    LocalDate start = today.minusDays(HISTORY_DAYS - 1L);
    if (firstFunded.isAfter(start)) {
      start = firstFunded;
    }

    PriceBoard live = market.prices();
    Closes closes = new Closes();
    Map<String, BigDecimal> coins = new HashMap<>();
    BigDecimal cash = BigDecimal.ZERO;
    int nextEntry = 0;
    int nextTrade = 0;
    List<PortfolioHistory.Point> points = new ArrayList<>();

    for (LocalDate day = start; !day.isAfter(today); day = day.plusDays(1)) {
      boolean isToday = day.equals(today);
      Instant cutoff = isToday ? now : day.plusDays(1).atStartOfDay(zone).toInstant();
      while (nextEntry < entries.size() && entries.get(nextEntry).getCreatedAt().isBefore(cutoff)) {
        cash = cash.add(entries.get(nextEntry++).getAmount());
      }
      while (nextTrade < fills.size() && fills.get(nextTrade).getExecutedAt().isBefore(cutoff)) {
        Trade t = fills.get(nextTrade++);
        BigDecimal signed = t.getSide() == Side.BUY ? t.getQuantity() : t.getQuantity().negate();
        coins.merge(t.getSymbol(), signed, BigDecimal::add);
      }

      BigDecimal value = cash;
      for (Map.Entry<String, BigDecimal> c : coins.entrySet()) {
        if (c.getValue().signum() == 0) {
          continue;
        }
        TrackedAsset asset = TrackedAsset.fromSymbol(c.getKey()).orElse(null);
        if (asset == null) {
          continue;
        }
        BigDecimal price =
            isToday ? live.prices().get(asset) : closeOn(closes, asset, cutoff, live);
        if (price != null) {
          value = value.add(c.getValue().multiply(price));
        }
      }
      points.add(new PortfolioHistory.Point(day, Decimals.money(money(value))));
    }
    return new PortfolioHistory(points);
  }

  /** The last close before {@code cutoff}; the first known close or the live price otherwise. */
  private BigDecimal closeOn(Closes closes, TrackedAsset asset, Instant cutoff, PriceBoard live) {
    NavigableMap<Instant, BigDecimal> fine =
        closes.fine.computeIfAbsent(asset, a -> market.closes(a, FINE_CLOSES_DAYS));
    if (!fine.isEmpty() && fine.firstKey().isBefore(cutoff)) {
      return fine.lowerEntry(cutoff).getValue();
    }
    // Older than the 30-day candles: the coarser 90-day ones, fetched only when needed
    NavigableMap<Instant, BigDecimal> coarse =
        closes.coarse.computeIfAbsent(asset, a -> market.closes(a, HISTORY_DAYS));
    Map.Entry<Instant, BigDecimal> at = coarse.lowerEntry(cutoff);
    if (at == null) {
      at = coarse.firstEntry();
    }
    if (at == null) {
      at = fine.firstEntry();
    }
    return at != null ? at.getValue() : live.prices().get(asset);
  }

  /** Closes fetched during one history build, per coin and candle size. */
  private static final class Closes {
    final Map<TrackedAsset, NavigableMap<Instant, BigDecimal>> fine =
        new EnumMap<>(TrackedAsset.class);
    final Map<TrackedAsset, NavigableMap<Instant, BigDecimal>> coarse =
        new EnumMap<>(TrackedAsset.class);
  }

  private static BigDecimal money(BigDecimal value) {
    return value.setScale(2, RoundingMode.HALF_UP);
  }
}
