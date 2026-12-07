"use client";

import { useState } from "react";
import Link from "next/link";
import { ArrowRightIcon, CoinsIcon, LineChartIcon } from "lucide-react";
import { useCurrentUser } from "@/components/session-provider";
import { PageHeader } from "@/components/page-header";
import { ChangePill, trendColor } from "@/components/market/change-pill";
import { CoinIcon } from "@/components/market/coin-icon";
import { FreshnessBadge } from "@/components/market/freshness-badge";
import { LoadError } from "@/components/market/load-error";
import { PriceChart, rangeChange } from "@/components/market/price-chart";
import { RangeSwitcher } from "@/components/market/range-switcher";
import { Sparkline } from "@/components/market/sparkline";
import {
  AllocationChart,
  type PortfolioValue,
} from "@/components/portfolio/allocation-chart";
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
import type { Wallet } from "@/lib/api/client";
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
import { useApi } from "@/lib/api/use-api";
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
  const firstName = user.displayName.split(" ")[0];
  // Real practice cash from the Alpaca sandbox (FR-03). There are no coins to hold
  // until trading lands (T13), so the portfolio is the wallet's cash alone.
  const wallet = useApi<Wallet>("/wallet", { refreshMs: WALLET_REFRESH_MS });
  const portfolio = wallet.data ? cashOnly(wallet.data) : undefined;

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

      <KpiRow assets={assets} portfolio={portfolio} />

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
            <CardDescription>Total value over time</CardDescription>
          </CardHeader>
          <CardContent>
            <EmptyState
              icon={<LineChartIcon aria-hidden className="size-5" />}
              title="Your history starts with your first trade"
              description="Once you buy a coin, this chart tracks your portfolio's value day by day."
            />
          </CardContent>
        </Card>
        <Card>
          <CardHeader>
            <CardTitle>Allocation</CardTitle>
            <CardDescription>Share of portfolio value</CardDescription>
          </CardHeader>
          <CardContent>
            {portfolio ? (
              <AllocationChart portfolio={portfolio} />
            ) : wallet.error ? (
              <LoadError
                error={wallet.error}
                onRetry={wallet.reload}
                what="your wallet"
              />
            ) : (
              <Skeleton className="h-48 rounded-xl" />
            )}
          </CardContent>
        </Card>
      </div>

      <Card>
        <CardHeader>
          <CardTitle>Holdings</CardTitle>
          <CardDescription>Valued at current prices (FR-04)</CardDescription>
        </CardHeader>
        <CardContent>
          <EmptyState
            icon={<CoinsIcon aria-hidden className="size-5" />}
            title="No coins yet"
            description="Your practice cash is ready. Browse the markets to pick your first coin; buying opens up soon."
            action={
              <Button asChild size="sm" variant="outline">
                <Link href="/markets">Browse markets</Link>
              </Button>
            }
          />
        </CardContent>
      </Card>
    </div>
  );
}

/** The wallet is polled slowly; it only changes when a deposit settles. */
const WALLET_REFRESH_MS = 60_000;

function cashOnly(wallet: Wallet): PortfolioValue {
  return {
    cashBalance: wallet.cashBalance,
    holdingsValue: "0.00",
    totalValue: wallet.cashBalance,
    holdings: [],
  };
}

function EmptyState({
  icon,
  title,
  description,
  action,
}: {
  icon: React.ReactNode;
  title: string;
  description: string;
  action?: React.ReactNode;
}) {
  return (
    <div className="flex flex-col items-center gap-2 py-10 text-center">
      <span className="flex size-10 items-center justify-center rounded-full bg-muted text-muted-foreground">
        {icon}
      </span>
      <p className="text-sm font-medium">{title}</p>
      <p className="max-w-sm text-sm text-muted-foreground">{description}</p>
      {action && <div className="mt-2">{action}</div>}
    </div>
  );
}

function KpiRow({
  assets,
  portfolio,
}: {
  assets: AssetQuote[] | undefined;
  portfolio: PortfolioValue | undefined;
}) {
  const btc = assets?.find((a) => a.symbol === "BTC");
  const money = (v: string | undefined) => (v ? formatMoney(v) : undefined);

  return (
    <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
      <Kpi
        label="Portfolio value"
        value={money(portfolio?.totalValue)}
        footer={<span className="text-muted-foreground">Cash plus coins</span>}
      />
      <Kpi
        label="Cash balance"
        value={money(portfolio?.cashBalance)}
        footer={
          <span className="text-muted-foreground">Available to trade</span>
        }
      />
      <Kpi
        label="Holdings value"
        value={money(portfolio?.holdingsValue)}
        footer={<span className="text-muted-foreground">No coins yet</span>}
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
}: {
  label: string;
  /** Undefined while the wallet loads. */
  value: string | undefined;
  footer: React.ReactNode;
}) {
  return (
    <Card size="sm" className="px-4">
      <span className="text-xs font-medium text-muted-foreground">{label}</span>
      {value ? (
        <div className="figure text-2xl font-semibold tracking-tight">
          {value}
        </div>
      ) : (
        <Skeleton className="h-8 w-32" />
      )}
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
