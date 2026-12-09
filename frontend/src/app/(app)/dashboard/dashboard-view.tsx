"use client";

import { useState } from "react";
import Link from "next/link";
import { ArrowRightIcon, StarIcon, XIcon } from "lucide-react";
import { toast } from "sonner";
import { EmptyState } from "@/components/empty-state";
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
  AllocationCard,
  HoldingsCard,
  PerformanceCard,
} from "@/components/portfolio/portfolio-cards";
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
import { ApiError } from "@/lib/api/client";
import { Tabs, TabsList, TabsTrigger } from "@/components/ui/tabs";
import {
  toChartNumber,
  useMarketAssets,
  candlePoints,
  useOhlc,
  type AssetQuote,
  type RangeDays,
} from "@/lib/api/market";
import {
  totalUnrealizedPnl,
  usePortfolio,
  type Portfolio,
} from "@/lib/api/portfolio";
import { removeFromWatchlist } from "@/lib/api/watchlist";
import {
  formatMoney,
  formatPercent,
  formatPrice,
  formatSignedMoney,
  isNegative,
} from "@/lib/format";
import { cn } from "@/lib/utils";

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
  // A brand-new user (tour not seen yet) is welcomed, not welcomed back (T21). Fixed
  // for this visit, so finishing the tour does not change the heading under them.
  const [firstVisit] = useState(() => !user.tourSeen);
  // Cash from the wallet ledger plus coins at current prices (FR-04)
  const portfolio = usePortfolio();

  return (
    <div className="flex flex-col gap-6">
      <PageHeader
        title={`${firstVisit ? "Welcome" : "Welcome back"}, ${firstName}`}
        description={today.format(new Date())}
      >
        {market.data && <FreshnessBadge freshness={market.data.freshness} />}
        <Button asChild size="sm" data-tour="make-trade">
          <Link href="/markets">
            Make a trade
            <ArrowRightIcon data-icon="inline-end" />
          </Link>
        </Button>
      </PageHeader>

      <KpiRow assets={assets} portfolio={portfolio.data} />

      <div className="grid gap-4 lg:grid-cols-3">
        <MarketChartCard assets={assets} />
        <MoversCard
          assets={assets}
          error={market.error}
          onRetry={market.reload}
        />
      </div>

      <div className="grid gap-4 lg:grid-cols-3">
        <PerformanceCard className="lg:col-span-2" />
        <AllocationCard portfolio={portfolio} />
      </div>

      <WatchlistCard portfolio={portfolio} />
      <HoldingsCard portfolio={portfolio} assets={assets} />
    </div>
  );
}

function KpiRow({
  assets,
  portfolio,
}: {
  assets: AssetQuote[] | undefined;
  portfolio: Portfolio | undefined;
}) {
  const pnl = portfolio ? totalUnrealizedPnl(portfolio) : undefined;
  const coins = portfolio?.holdings.length ?? 0;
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
        label="Coin value"
        value={money(portfolio?.holdingsValue)}
        footer={
          !portfolio ? null : coins === 0 ? (
            <span className="text-muted-foreground">No coins yet</span>
          ) : (
            <span className="text-muted-foreground">
              {coins} {coins === 1 ? "coin" : "coins"} ·{" "}
              <span className={cn("figure font-medium", trendColor(pnl!))}>
                {formatSignedMoney(pnl!)}
              </span>{" "}
              unrealized
            </span>
          )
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
            key={`${symbol}-${days}`}
            points={ohlc.data && candlePoints(ohlc.data.candles)}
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

/** The coins the user follows (FR-09, TC017). Coins are added with the star on a coin page. */
function WatchlistCard({
  portfolio,
}: {
  portfolio: ReturnType<typeof usePortfolio>;
}) {
  const [removing, setRemoving] = useState<string>();
  const watchlist = portfolio.data?.watchlist;

  async function remove(symbol: string) {
    setRemoving(symbol);
    try {
      await removeFromWatchlist(symbol);
      portfolio.reload();
    } catch (e) {
      toast.error(
        e instanceof ApiError ? e.message : "Could not update your watchlist.",
      );
    } finally {
      setRemoving(undefined);
    }
  }

  return (
    <Card>
      <CardHeader>
        <CardTitle>Watchlist</CardTitle>
        <CardDescription>Coins you follow</CardDescription>
      </CardHeader>
      <CardContent>
        {portfolio.error && !watchlist ? (
          <LoadError
            error={portfolio.error}
            onRetry={portfolio.reload}
            what="your watchlist"
          />
        ) : !watchlist ? (
          <Skeleton className="h-40 rounded-xl" />
        ) : watchlist.length === 0 ? (
          <EmptyState
            icon={<StarIcon aria-hidden className="size-5" />}
            title="No coins yet"
            description="Open a coin and press Watch to follow its price here."
            action={
              <Button asChild variant="outline" size="sm">
                <Link href="/markets">Browse markets</Link>
              </Button>
            }
          />
        ) : (
          <ul className="grid gap-2 sm:grid-cols-2 xl:grid-cols-4">
            {watchlist.map((a) => (
              <li
                key={a.symbol}
                className="flex items-center gap-1 rounded-lg border pr-1"
              >
                <Link
                  href={`/markets/${a.symbol}`}
                  className="flex min-w-0 flex-1 items-center gap-3 rounded-lg px-3 py-2.5 transition-colors hover:bg-accent/50"
                >
                  <CoinIcon symbol={a.symbol} imageUrl={a.imageUrl} size={28} />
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
                <Button
                  variant="ghost"
                  size="icon"
                  className="size-7 text-muted-foreground"
                  aria-label={`Remove ${a.symbol} from watchlist`}
                  disabled={removing === a.symbol}
                  onClick={() => void remove(a.symbol)}
                >
                  <XIcon />
                </Button>
              </li>
            ))}
          </ul>
        )}
      </CardContent>
    </Card>
  );
}
