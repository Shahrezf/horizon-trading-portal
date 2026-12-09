"use client";

import { useState, useSyncExternalStore } from "react";
import Link from "next/link";
import { ArrowLeftIcon, SearchXIcon } from "lucide-react";
import { ChangePill, trendColor } from "@/components/market/change-pill";
import { CandleChart } from "@/components/market/candle-chart";
import { CoinIcon } from "@/components/market/coin-icon";
import { FreshnessBadge } from "@/components/market/freshness-badge";
import { LoadError } from "@/components/market/load-error";
import {
  PriceChart,
  pointsChange,
  rangeChange,
} from "@/components/market/price-chart";
import { RangeSwitcher } from "@/components/market/range-switcher";
import { WatchlistButton } from "@/components/market/watchlist-button";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/components/ui/card";
import { Skeleton } from "@/components/ui/skeleton";
import { PositionCard } from "@/components/trade/position-card";
import { TradePanel } from "@/components/trade/trade-panel";
import {
  RANGES,
  candlePoints,
  toChartNumber,
  useAsset,
  useOhlc,
  useSeries,
  type AssetDetail,
  type ChartRange,
  type PricePoint,
} from "@/lib/api/market";
import { usePortfolio } from "@/lib/api/portfolio";
import {
  formatCompactMoney,
  formatMoney,
  formatPercent,
  formatPrice,
} from "@/lib/format";
import { cn } from "@/lib/utils";

export function AssetView({ symbol }: { symbol: string }) {
  // Live first (F7): the last day, with each new price added as the asset poll brings it
  const [range, setRange] = useState<ChartRange>("live");
  const live = range === "live";
  const asset = useAsset(symbol);
  const [chartStyle, setChartStyle] = useChartStyle();
  const candles = chartStyle === "candles";
  const ohlc = useOhlc(live ? null : symbol, live ? 1 : range);
  const series = useSeries(live ? symbol : null);
  const livePoints = useLivePoints(symbol, series.data?.points, asset.data);
  // Shared by the position card and the trade panel (FR-04)
  const portfolio = usePortfolio();

  if (asset.error?.code === "UNKNOWN_ASSET" || asset.error?.status === 404) {
    return <UnknownCoin symbol={symbol} />;
  }

  const a = asset.data;
  const chart = live ? series : ohlc;
  const points = live
    ? livePoints
    : ohlc.data && candlePoints(ohlc.data.candles);
  const change = live
    ? livePoints
      ? pointsChange(livePoints)
      : null
    : ohlc.data
      ? rangeChange(ohlc.data.candles)
      : null;
  const rangeLabel = live
    ? "Live"
    : (RANGES.find((r) => r.days === range)?.label ?? "");
  const paused = asset.data?.freshness.stale ?? false;

  return (
    <div className="flex flex-col gap-6">
      <Link
        href="/markets"
        className="inline-flex w-fit items-center gap-1.5 text-sm text-muted-foreground hover:text-foreground"
      >
        <ArrowLeftIcon aria-hidden className="size-4" />
        Markets
      </Link>

      {asset.error && !a ? (
        <LoadError error={asset.error} onRetry={asset.reload} what={symbol} />
      ) : (
        <AssetHeader asset={a} symbol={symbol} />
      )}

      {/* A fixed-width trade column, so the panel never gets cramped beside the chart (T21) */}
      <div className="grid gap-4 lg:grid-cols-[minmax(0,1fr)_20rem] xl:grid-cols-[minmax(0,1fr)_22rem]">
        <Card className="min-w-0">
          <ChartStyleToggle value={chartStyle} onChange={setChartStyle} />
          {candles ? (
            <CardContent>
              <CandleChart key={symbol} symbol={symbol} />
            </CardContent>
          ) : (
            <>
              <CardHeader className="flex flex-wrap items-start justify-between gap-3">
                <div>
                  <CardDescription className="flex items-center gap-1.5">
                    Price · {rangeLabel}
                    {live && !paused && (
                      <span className="relative flex size-2" aria-hidden>
                        <span className="absolute inline-flex size-full animate-ping rounded-full bg-gain opacity-60 motion-reduce:hidden" />
                        <span className="relative inline-flex size-2 rounded-full bg-gain" />
                      </span>
                    )}
                    {live && paused && <span>(paused, prices are stale)</span>}
                  </CardDescription>
                  <div className="mt-1 flex items-baseline gap-2">
                    {change !== null ? (
                      <span
                        className={cn(
                          "figure text-lg font-semibold",
                          trendColor(change),
                        )}
                      >
                        {formatPercent(change)}
                      </span>
                    ) : (
                      <Skeleton className="h-6 w-16" />
                    )}
                    <span className="text-xs text-muted-foreground">
                      {live ? "over the last 24 hours" : "over this range"}
                    </span>
                  </div>
                </div>
                <RangeSwitcher value={range} onChange={setRange} withLive />
              </CardHeader>
              <CardContent>
                {chart.error && !chart.data ? (
                  <LoadError
                    error={chart.error}
                    onRetry={chart.reload}
                    what="the chart"
                  />
                ) : (
                  <PriceChart
                    key={`${symbol}-${range}`}
                    points={points}
                    loading={chart.loading}
                    live={live}
                  />
                )}
              </CardContent>
            </>
          )}
        </Card>

        <div className="flex flex-col gap-4">
          <PositionCard symbol={symbol} portfolio={portfolio} />
          <TradePanel asset={a} portfolio={portfolio} />
          <StatsCard asset={a} />
        </div>
      </div>
    </div>
  );
}

type ChartStyle = "line" | "candles";
const CHART_STYLE_KEY = "hz-chart-style";
const chartStyleListeners = new Set<() => void>();

/** The chart the user last picked (F11 mockup). A display preference, kept in this browser. */
function useChartStyle(): [ChartStyle, (style: ChartStyle) => void] {
  const style = useSyncExternalStore(
    (onChange) => {
      chartStyleListeners.add(onChange);
      return () => chartStyleListeners.delete(onChange);
    },
    () =>
      localStorage.getItem(CHART_STYLE_KEY) === "candles" ? "candles" : "line",
    () => "line" as const,
  );
  const set = (next: ChartStyle) => {
    localStorage.setItem(CHART_STYLE_KEY, next);
    chartStyleListeners.forEach((l) => l());
  };
  return [style, set];
}

function ChartStyleToggle({
  value,
  onChange,
}: {
  value: ChartStyle;
  onChange: (style: ChartStyle) => void;
}) {
  return (
    <div className="flex items-center justify-between gap-2 px-6">
      <div
        role="group"
        aria-label="Chart style"
        className="inline-flex rounded-md border p-0.5"
      >
        {(
          [
            ["line", "Line"],
            ["candles", "Candles"],
          ] as const
        ).map(([style, label]) => (
          <Button
            key={style}
            size="sm"
            variant={value === style ? "secondary" : "ghost"}
            aria-pressed={value === style}
            className="h-7"
            onClick={() => onChange(style)}
          >
            {label}
          </Button>
        ))}
      </div>
      {value === "candles" && <Badge variant="outline">Preview</Badge>}
    </div>
  );
}

/**
 * The day of prices from the series, plus each new price the asset poll brings (about
 * every 1 to 2 minutes, when the backend refreshes from CoinGecko). Stale prices are
 * not added, so the line only moves on fresh data.
 */
function useLivePoints(
  symbol: string,
  series: PricePoint[] | undefined,
  asset: AssetDetail | undefined,
): PricePoint[] | undefined {
  const [tail, setTail] = useState<{ symbol: string; points: PricePoint[] }>({
    symbol,
    points: [],
  });
  const [seen, setSeen] = useState<string>();

  const price = asset?.symbol === symbol ? asset.price : undefined;
  const asOf = asset?.freshness.asOf;
  const key = `${symbol}|${asOf}|${price}`;
  if (price && asOf && !asset?.freshness.stale && key !== seen) {
    // Adjusting state while rendering, as React recommends for derived updates
    setSeen(key);
    const time = Math.floor(Date.parse(asOf) / 1000);
    if (Number.isFinite(time)) {
      const kept = tail.symbol === symbol ? tail.points : [];
      const lastTime = kept.at(-1)?.time ?? 0;
      if (time > lastTime) {
        setTail({ symbol, points: [...kept, { time, price }].slice(-500) });
      }
    }
  }

  if (!series) return undefined;
  const lastSeries = series.at(-1)?.time ?? 0;
  const extra =
    tail.symbol === symbol
      ? tail.points.filter((p) => p.time > lastSeries)
      : [];
  return extra.length ? [...series, ...extra] : series;
}

function AssetHeader({
  asset,
  symbol,
}: {
  asset: AssetDetail | undefined;
  symbol: string;
}) {
  if (!asset) {
    return (
      <div className="flex items-center gap-4">
        <Skeleton className="size-12 rounded-full" />
        <div className="flex flex-col gap-2">
          <Skeleton className="h-5 w-32" />
          <Skeleton className="h-8 w-48" />
        </div>
      </div>
    );
  }
  return (
    <div className="flex flex-wrap items-end justify-between gap-4">
      <div className="flex items-center gap-4">
        <CoinIcon symbol={symbol} imageUrl={asset.imageUrl} size={48} />
        <div>
          <div className="flex items-center gap-2">
            <h1 className="text-lg font-semibold">{asset.name}</h1>
            <Badge variant="secondary">{asset.symbol}</Badge>
          </div>
          <div className="mt-0.5 flex flex-wrap items-center gap-3">
            <span className="figure text-3xl font-semibold tracking-tight">
              {formatPrice(asset.price)}
            </span>
            <ChangePill value={asset.change24hPercent} />
          </div>
        </div>
      </div>
      <div className="flex items-center gap-2">
        <FreshnessBadge freshness={asset.freshness} />
        <WatchlistButton symbol={symbol} />
      </div>
    </div>
  );
}

function StatsCard({ asset }: { asset: AssetDetail | undefined }) {
  return (
    <Card>
      <CardHeader>
        <CardTitle>Market stats</CardTitle>
      </CardHeader>
      <CardContent className="flex flex-col gap-4">
        {asset ? (
          <>
            <dl className="grid grid-cols-2 gap-x-4 gap-y-3">
              <Stat
                label="Market cap"
                value={formatCompactMoney(asset.marketCap)}
                title={formatMoney(asset.marketCap)}
              />
              <Stat
                label="Volume · 24h"
                value={formatCompactMoney(asset.volume24h)}
                title={formatMoney(asset.volume24h)}
              />
              <Stat label="High · 24h" value={formatPrice(asset.high24h)} />
              <Stat label="Low · 24h" value={formatPrice(asset.low24h)} />
            </dl>
            <DayRange asset={asset} />
          </>
        ) : (
          <div className="grid grid-cols-2 gap-3">
            {[0, 1, 2, 3].map((i) => (
              <Skeleton key={i} className="h-10" />
            ))}
          </div>
        )}
      </CardContent>
    </Card>
  );
}

function Stat({
  label,
  value,
  title,
}: {
  label: string;
  value: string;
  title?: string;
}) {
  return (
    <div>
      <dt className="text-xs text-muted-foreground">{label}</dt>
      <dd className="figure font-medium" title={title}>
        {value}
      </dd>
    </div>
  );
}

/** Where today's price sits between the 24h low and high. */
function DayRange({ asset }: { asset: AssetDetail }) {
  const low = toChartNumber(asset.low24h);
  const high = toChartNumber(asset.high24h);
  const price = toChartNumber(asset.price);
  const pct =
    high > low
      ? Math.min(100, Math.max(0, ((price - low) / (high - low)) * 100))
      : 50;
  return (
    <div>
      <div className="mb-1.5 flex justify-between text-xs text-muted-foreground">
        <span>24h low</span>
        <span>24h high</span>
      </div>
      <div
        className="relative h-1.5 rounded-full bg-gradient-to-r from-loss/60 via-muted-foreground/30 to-gain/60"
        role="img"
        aria-label={`Current price is ${Math.round(pct)}% of the way from the 24 hour low to the high`}
      >
        <span
          className="absolute top-1/2 size-3 -translate-x-1/2 -translate-y-1/2 rounded-full border-2 border-card bg-foreground shadow"
          style={{ left: `${pct}%` }}
        />
      </div>
    </div>
  );
}

function UnknownCoin({ symbol }: { symbol: string }) {
  return (
    <Card className="mx-auto mt-8 max-w-md text-center">
      <CardHeader className="items-center">
        <SearchXIcon
          aria-hidden
          className="mx-auto size-8 text-muted-foreground"
        />
        <CardTitle>We don&apos;t list {symbol}</CardTitle>
        <CardDescription>
          Horizon lists 30 major coins. Pick one from the markets list.
        </CardDescription>
      </CardHeader>
      <CardContent>
        <Button asChild>
          <Link href="/markets">Back to markets</Link>
        </Button>
      </CardContent>
    </Card>
  );
}
