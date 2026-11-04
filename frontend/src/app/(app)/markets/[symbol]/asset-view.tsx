"use client";

import { useState } from "react";
import Link from "next/link";
import {
  ArrowLeftIcon,
  LockIcon,
  SearchXIcon,
  TriangleAlertIcon,
} from "lucide-react";
import { ChangePill, trendColor } from "@/components/market/change-pill";
import { CoinIcon } from "@/components/market/coin-icon";
import { FreshnessBadge } from "@/components/market/freshness-badge";
import { LoadError } from "@/components/market/load-error";
import { PriceChart, rangeChange } from "@/components/market/price-chart";
import { RangeSwitcher } from "@/components/market/range-switcher";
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
import { Tabs, TabsList, TabsTrigger } from "@/components/ui/tabs";
import {
  RANGES,
  toChartNumber,
  useAsset,
  useOhlc,
  type AssetDetail,
  type RangeDays,
} from "@/lib/api/market";
import {
  formatCompactMoney,
  formatMoney,
  formatPercent,
  formatPrice,
} from "@/lib/format";
import { cn } from "@/lib/utils";

export function AssetView({ symbol }: { symbol: string }) {
  const [days, setDays] = useState<RangeDays>(7);
  const asset = useAsset(symbol);
  const ohlc = useOhlc(symbol, days);

  if (asset.error?.code === "UNKNOWN_ASSET" || asset.error?.status === 404) {
    return <UnknownCoin symbol={symbol} />;
  }

  const a = asset.data;
  const change = ohlc.data ? rangeChange(ohlc.data.candles) : null;
  const rangeLabel = RANGES.find((r) => r.days === days)?.label ?? "";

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

      <div className="grid gap-4 lg:grid-cols-3">
        <Card className="lg:col-span-2">
          <CardHeader className="flex flex-wrap items-start justify-between gap-3">
            <div>
              <CardDescription>Price · {rangeLabel}</CardDescription>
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
                  over this range
                </span>
              </div>
            </div>
            <RangeSwitcher value={days} onChange={setDays} />
          </CardHeader>
          <CardContent>
            {ohlc.error && !ohlc.data ? (
              <LoadError
                error={ohlc.error}
                onRetry={ohlc.reload}
                what="the chart"
              />
            ) : (
              <PriceChart
                candles={ohlc.data?.candles}
                days={days}
                loading={ohlc.loading}
              />
            )}
          </CardContent>
        </Card>

        <div className="flex flex-col gap-4">
          <StatsCard asset={a} />
          <TradeCard asset={a} />
        </div>
      </div>
    </div>
  );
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
      <FreshnessBadge freshness={asset.freshness} />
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

/** Order entry placeholder: trading arrives with T13/T14 (Alpaca sandbox). */
function TradeCard({ asset }: { asset: AssetDetail | undefined }) {
  const stale = asset?.freshness.stale ?? false;
  return (
    <Card>
      <CardHeader>
        <CardTitle>Trade {asset?.symbol}</CardTitle>
        <CardDescription>Practice orders with simulated money.</CardDescription>
      </CardHeader>
      <CardContent className="flex flex-col gap-3">
        <Tabs defaultValue="buy">
          <TabsList className="w-full">
            <TabsTrigger value="buy" disabled>
              Buy
            </TabsTrigger>
            <TabsTrigger value="sell" disabled>
              Sell
            </TabsTrigger>
          </TabsList>
        </Tabs>
        {stale ? (
          <p className="flex items-start gap-2 rounded-lg bg-amber-50 p-3 text-xs text-amber-900 dark:bg-amber-950 dark:text-amber-200">
            <TriangleAlertIcon
              aria-hidden
              className="mt-0.5 size-3.5 shrink-0"
            />
            Prices are out of date, so trading is paused until they refresh
            (TC012).
          </p>
        ) : (
          <p className="flex items-start gap-2 rounded-lg bg-muted p-3 text-xs text-muted-foreground">
            <LockIcon aria-hidden className="mt-0.5 size-3.5 shrink-0" />
            Buying and selling open in the next release, through the Alpaca
            practice brokerage.
          </p>
        )}
        <Button disabled className="w-full">
          Review order
        </Button>
      </CardContent>
    </Card>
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
          Horizon tracks ten major coins. Pick one from the markets list.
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
