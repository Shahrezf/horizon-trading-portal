"use client";

import { useState } from "react";
import Link from "next/link";
import { ArrowRightIcon } from "lucide-react";
import { useCurrentUser } from "@/components/session-provider";
import { PageHeader } from "@/components/page-header";
import { SampleDataBadge } from "@/components/sample-data-badge";
import { ChangePill, trendColor } from "@/components/market/change-pill";
import { CoinIcon } from "@/components/market/coin-icon";
import { FreshnessBadge } from "@/components/market/freshness-badge";
import { LoadError } from "@/components/market/load-error";
import { PriceChart, rangeChange } from "@/components/market/price-chart";
import { RangeSwitcher } from "@/components/market/range-switcher";
import { Sparkline } from "@/components/market/sparkline";
import { AllocationChart } from "@/components/portfolio/allocation-chart";
import { HoldingsTable } from "@/components/portfolio/holdings-table";
import { PerformanceChart } from "@/components/portfolio/performance-chart";
import { Button } from "@/components/ui/button";
import {
  Card,
  CardAction,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/components/ui/card";
import { Skeleton } from "@/components/ui/skeleton";
import { Tabs, TabsList, TabsTrigger } from "@/components/ui/tabs";
import {
  toChartNumber,
  useMarketAssets,
  useOhlc,
  type AssetQuote,
  type RangeDays,
} from "@/lib/api/market";
import {
  formatMoney,
  formatPercent,
  formatPrice,
  isNegative,
} from "@/lib/format";
import { SAMPLE_HISTORY, SAMPLE_PORTFOLIO } from "@/lib/sample-portfolio";
import { cn } from "@/lib/utils";
import { DepositPendingNotice } from "./deposit-pending-notice";

const FEATURED = ["BTC", "ETH", "SOL"] as const;

const today = new Intl.DateTimeFormat("en-US", {
  weekday: "long",
  month: "long",
  day: "numeric",
});

export function DashboardView() {
  const user = useCurrentUser();
  const market = useMarketAssets();
  const assets = market.data?.assets;
  const images = Object.fromEntries(
    (assets ?? []).map((a) => [a.symbol, a.imageUrl]),
  );
  const firstName = user.displayName.split(" ")[0];

  return (
    <div className="flex flex-col gap-6">
      <PageHeader
        title={`Welcome back, ${firstName}`}
        description={today.format(new Date())}
      >
        {market.data && <FreshnessBadge freshness={market.data.freshness} />}
        <Button asChild size="sm">
          <Link href="/markets">
            Browse markets
            <ArrowRightIcon data-icon="inline-end" />
          </Link>
        </Button>
      </PageHeader>

      <DepositPendingNotice />

      <KpiRow assets={assets} />

      <div className="grid gap-4 lg:grid-cols-3">
        <MarketChartCard assets={assets} />
        <MoversCard
          assets={assets}
          error={market.error}
          onRetry={market.reload}
        />
      </div>

      <div className="grid gap-4 lg:grid-cols-3">
        <Card className="lg:col-span-2">
          <CardHeader>
            <CardTitle>Portfolio performance</CardTitle>
            <CardDescription>Total value, last 30 days</CardDescription>
            <CardAction>
              <SampleDataBadge />
            </CardAction>
          </CardHeader>
          <CardContent>
            <PerformanceChart points={SAMPLE_HISTORY} />
          </CardContent>
        </Card>
        <Card>
          <CardHeader>
            <CardTitle>Allocation</CardTitle>
            <CardDescription>Share of portfolio value</CardDescription>
            <CardAction>
              <SampleDataBadge />
            </CardAction>
          </CardHeader>
          <CardContent>
            <AllocationChart portfolio={SAMPLE_PORTFOLIO} />
          </CardContent>
        </Card>
      </div>

      <Card className="gap-0 pb-0">
        <CardHeader className="pb-4">
          <CardTitle>Holdings</CardTitle>
          <CardDescription>Valued at current prices (FR-04)</CardDescription>
          <CardAction>
            <SampleDataBadge />
          </CardAction>
        </CardHeader>
        <HoldingsTable holdings={SAMPLE_PORTFOLIO.holdings} images={images} />
      </Card>
    </div>
  );
}

function KpiRow({ assets }: { assets: AssetQuote[] | undefined }) {
  const first = SAMPLE_HISTORY[0].value;
  const last = SAMPLE_HISTORY[SAMPLE_HISTORY.length - 1].value;
  const monthChange = (
    ((toChartNumber(last) - toChartNumber(first)) / toChartNumber(first)) *
    100
  ).toFixed(4);
  const btc = assets?.find((a) => a.symbol === "BTC");

  return (
    <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
      <Kpi
        label="Portfolio value"
        value={formatMoney(SAMPLE_PORTFOLIO.totalValue)}
        sample
        footer={
          <span className={cn("figure", trendColor(monthChange))}>
            {formatPercent(monthChange)}{" "}
            <span className="text-muted-foreground">past 30 days</span>
          </span>
        }
      />
      <Kpi
        label="Cash balance"
        value={formatMoney(SAMPLE_PORTFOLIO.cashBalance)}
        sample
        footer={
          <span className="text-muted-foreground">Available to trade</span>
        }
      />
      <Kpi
        label="Holdings value"
        value={formatMoney(SAMPLE_PORTFOLIO.holdingsValue)}
        sample
        footer={
          <span className="text-muted-foreground">
            {SAMPLE_PORTFOLIO.holdings.length} assets
          </span>
        }
      />
      {btc ? (
        <Card
          size="sm"
          className="relative px-4 transition-colors hover:bg-accent/40"
        >
          <div className="flex items-center gap-2 text-xs font-medium text-muted-foreground">
            <CoinIcon symbol="BTC" imageUrl={btc.imageUrl} size={18} />
            Bitcoin price
          </div>
          <Link
            href="/markets/BTC"
            className="figure text-2xl font-semibold tracking-tight after:absolute after:inset-0"
          >
            {formatPrice(btc.price)}
          </Link>
          <div className="flex items-end justify-between gap-2">
            <ChangePill value={btc.change24hPercent} />
            <Sparkline
              points={btc.sparkline ?? []}
              down={isNegative(btc.change24hPercent)}
              className="h-8 w-24"
            />
          </div>
        </Card>
      ) : (
        <Skeleton className="h-[124px] rounded-xl" />
      )}
    </div>
  );
}

function Kpi({
  label,
  value,
  footer,
  sample,
}: {
  label: string;
  value: string;
  footer: React.ReactNode;
  sample?: boolean;
}) {
  return (
    <Card size="sm" className="px-4">
      <div className="flex items-center justify-between gap-2">
        <span className="text-xs font-medium text-muted-foreground">
          {label}
        </span>
        {sample && <SampleDataBadge />}
      </div>
      <div className="figure text-2xl font-semibold tracking-tight">
        {value}
      </div>
      <div className="text-xs">{footer}</div>
    </Card>
  );
}

/** Live chart for one of the big three coins, with range control. */
function MarketChartCard({ assets }: { assets: AssetQuote[] | undefined }) {
  const [symbol, setSymbol] = useState<(typeof FEATURED)[number]>("BTC");
  const [days, setDays] = useState<RangeDays>(7);
  const ohlc = useOhlc(symbol, days);
  const change = ohlc.data ? rangeChange(ohlc.data.candles) : null;
  // The current quote, so the headline matches the price shown everywhere else;
  // the last candle can lag it by up to one candle.
  const last =
    assets?.find((a) => a.symbol === symbol)?.price ??
    ohlc.data?.candles.at(-1)?.close;

  return (
    <Card className="lg:col-span-2">
      <CardHeader className="flex flex-wrap items-start justify-between gap-3">
        <div className="flex flex-col gap-2">
          <Tabs
            value={symbol}
            onValueChange={(v) => setSymbol(v as (typeof FEATURED)[number])}
          >
            <TabsList>
              {FEATURED.map((s) => (
                <TabsTrigger key={s} value={s}>
                  {s}
                </TabsTrigger>
              ))}
            </TabsList>
          </Tabs>
          <div className="flex items-baseline gap-2">
            {last ? (
              <span className="figure text-2xl font-semibold tracking-tight">
                {formatPrice(last)}
              </span>
            ) : (
              <Skeleton className="h-8 w-36" />
            )}
            {change !== null && (
              <span
                className={cn("figure text-sm font-medium", trendColor(change))}
              >
                {formatPercent(change)}
              </span>
            )}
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
  );
}

function MoversCard({
  assets,
  error,
  onRetry,
}: {
  assets: AssetQuote[] | undefined;
  error: ReturnType<typeof useMarketAssets>["error"];
  onRetry: () => void;
}) {
  const movers = assets
    ? [...assets]
        .sort(
          (a, b) =>
            Math.abs(toChartNumber(b.change24hPercent)) -
            Math.abs(toChartNumber(a.change24hPercent)),
        )
        .slice(0, 6)
    : undefined;

  return (
    <Card>
      <CardHeader>
        <CardTitle>Top movers</CardTitle>
        <CardDescription>Biggest 24h moves, up or down</CardDescription>
        <CardAction>
          <Button asChild variant="ghost" size="sm">
            <Link href="/markets">View all</Link>
          </Button>
        </CardAction>
      </CardHeader>
      <CardContent>
        {error && !assets ? (
          <LoadError error={error} onRetry={onRetry} what="prices" />
        ) : (
          <ul className="flex flex-col">
            {movers
              ? movers.map((a) => (
                  <li key={a.symbol}>
                    <Link
                      href={`/markets/${a.symbol}`}
                      className="-mx-2 flex items-center gap-3 rounded-lg px-2 py-2 transition-colors hover:bg-accent/50"
                    >
                      <CoinIcon
                        symbol={a.symbol}
                        imageUrl={a.imageUrl}
                        size={28}
                      />
                      <span className="min-w-0 flex-1">
                        <span className="block text-sm font-medium">
                          {a.symbol}
                        </span>
                        <span className="block truncate text-xs text-muted-foreground">
                          {a.name}
                        </span>
                      </span>
                      <span className="flex flex-col items-end gap-0.5">
                        <span className="figure text-sm font-medium">
                          {formatPrice(a.price)}
                        </span>
                        <ChangePill value={a.change24hPercent} />
                      </span>
                    </Link>
                  </li>
                ))
              : Array.from({ length: 6 }, (_, i) => (
                  <li key={i} className="flex items-center gap-3 py-2">
                    <Skeleton className="size-7 rounded-full" />
                    <Skeleton className="h-4 flex-1" />
                    <Skeleton className="h-8 w-20" />
                  </li>
                ))}
          </ul>
        )}
      </CardContent>
    </Card>
  );
}
