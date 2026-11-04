"use client";

import { useMemo, useState } from "react";
import Link from "next/link";
import { ChevronRightIcon, SearchIcon } from "lucide-react";
import { PageHeader } from "@/components/page-header";
import { ChangePill } from "@/components/market/change-pill";
import { CoinIcon } from "@/components/market/coin-icon";
import { FreshnessBadge } from "@/components/market/freshness-badge";
import { LoadError } from "@/components/market/load-error";
import { Sparkline } from "@/components/market/sparkline";
import { Card, CardContent } from "@/components/ui/card";
import { Input } from "@/components/ui/input";
import { Skeleton } from "@/components/ui/skeleton";
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from "@/components/ui/table";
import {
  toChartNumber,
  useMarketAssets,
  type AssetQuote,
} from "@/lib/api/market";
import { formatPrice, isNegative } from "@/lib/format";

export function MarketsView() {
  const { data, error, loading, reload } = useMarketAssets();
  const [query, setQuery] = useState("");

  const assets = useMemo(() => {
    const q = query.trim().toLowerCase();
    const all = data?.assets ?? [];
    return q
      ? all.filter(
          (a) =>
            a.symbol.toLowerCase().includes(q) ||
            a.name.toLowerCase().includes(q),
        )
      : all;
  }, [data, query]);

  return (
    <div className="flex flex-col gap-6">
      <PageHeader
        title="Markets"
        description="Prices for the coins you can practise with, from CoinGecko."
      >
        {data && <FreshnessBadge freshness={data.freshness} />}
      </PageHeader>

      <MarketSummary assets={data?.assets} />

      <Card className="gap-0 py-0">
        <div className="flex flex-wrap items-center justify-between gap-3 border-b px-4 py-3">
          <h2 className="font-semibold">All coins</h2>
          <div className="relative w-full sm:w-64">
            <SearchIcon
              aria-hidden
              className="pointer-events-none absolute top-1/2 left-2.5 size-4 -translate-y-1/2 text-muted-foreground"
            />
            <Input
              id="market-search"
              type="search"
              placeholder="Search coins"
              aria-label="Search coins"
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              className="pl-8"
            />
          </div>
        </div>
        <CardContent className="px-0">
          {error && !data ? (
            <div className="p-4">
              <LoadError error={error} onRetry={reload} what="prices" />
            </div>
          ) : (
            <Table>
              <TableHeader>
                <TableRow className="hover:bg-transparent">
                  <TableHead className="w-10 pl-4 text-right">#</TableHead>
                  <TableHead>Coin</TableHead>
                  <TableHead className="text-right">Price</TableHead>
                  <TableHead className="text-right">24h</TableHead>
                  <TableHead className="hidden text-right sm:table-cell">
                    Last 7 days
                  </TableHead>
                  <TableHead className="w-8 pr-4">
                    <span className="sr-only">Open</span>
                  </TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {loading
                  ? Array.from({ length: 6 }, (_, i) => <SkeletonRow key={i} />)
                  : assets.map((a, i) => (
                      <MarketRow key={a.symbol} asset={a} rank={i + 1} />
                    ))}
                {!loading && assets.length === 0 && (
                  <TableRow>
                    <TableCell
                      colSpan={6}
                      className="py-10 text-center text-muted-foreground"
                    >
                      No coins match &ldquo;{query}&rdquo;.
                    </TableCell>
                  </TableRow>
                )}
              </TableBody>
            </Table>
          )}
        </CardContent>
      </Card>
    </div>
  );
}

function MarketRow({ asset, rank }: { asset: AssetQuote; rank: number }) {
  const href = `/markets/${asset.symbol}`;
  const down = isNegative(asset.change24hPercent);
  return (
    <TableRow className="group relative">
      <TableCell className="pl-4 text-right text-muted-foreground figure">
        {rank}
      </TableCell>
      <TableCell>
        <Link
          href={href}
          className="flex items-center gap-3 after:absolute after:inset-0 focus-visible:outline-none"
        >
          <CoinIcon symbol={asset.symbol} imageUrl={asset.imageUrl} />
          <span className="min-w-0">
            <span className="block font-medium group-hover:text-primary">
              {asset.name}
            </span>
            <span className="block text-xs text-muted-foreground">
              {asset.symbol}
            </span>
          </span>
        </Link>
      </TableCell>
      <TableCell className="figure text-right font-medium">
        {formatPrice(asset.price)}
      </TableCell>
      <TableCell className="text-right">
        <ChangePill value={asset.change24hPercent} />
      </TableCell>
      <TableCell className="hidden sm:table-cell">
        <div className="flex justify-end">
          <Sparkline
            points={asset.sparkline ?? []}
            down={sevenDayDown(asset, down)}
          />
        </div>
      </TableCell>
      <TableCell className="pr-4 text-muted-foreground">
        <ChevronRightIcon
          aria-hidden
          className="size-4 transition-transform group-hover:translate-x-0.5"
        />
      </TableCell>
    </TableRow>
  );
}

/** Colour the 7-day line by its own direction, falling back to the 24h change. */
function sevenDayDown(asset: AssetQuote, fallback: boolean) {
  const s = asset.sparkline ?? [];
  if (s.length < 2) return fallback;
  return toChartNumber(s[s.length - 1]) < toChartNumber(s[0]);
}

function SkeletonRow() {
  return (
    <TableRow>
      <TableCell className="pl-4">
        <Skeleton className="ml-auto h-4 w-4" />
      </TableCell>
      <TableCell>
        <div className="flex items-center gap-3">
          <Skeleton className="size-8 rounded-full" />
          <div className="flex flex-col gap-1.5">
            <Skeleton className="h-4 w-24" />
            <Skeleton className="h-3 w-10" />
          </div>
        </div>
      </TableCell>
      <TableCell>
        <Skeleton className="ml-auto h-4 w-20" />
      </TableCell>
      <TableCell>
        <Skeleton className="ml-auto h-5 w-16" />
      </TableCell>
      <TableCell className="hidden sm:table-cell">
        <Skeleton className="ml-auto h-10 w-28" />
      </TableCell>
      <TableCell />
    </TableRow>
  );
}

/** Top gainer, top loser and how many coins are up today. */
function MarketSummary({ assets }: { assets: AssetQuote[] | undefined }) {
  if (!assets) {
    return (
      <div className="grid gap-4 sm:grid-cols-3">
        {[0, 1, 2].map((i) => (
          <Skeleton key={i} className="h-[92px] rounded-xl" />
        ))}
      </div>
    );
  }
  const byChange = [...assets].sort(
    (a, b) =>
      toChartNumber(b.change24hPercent) - toChartNumber(a.change24hPercent),
  );
  const gainer = byChange[0];
  const loser = byChange[byChange.length - 1];
  const up = assets.filter((a) => !isNegative(a.change24hPercent)).length;

  return (
    <div className="grid gap-4 sm:grid-cols-3">
      {gainer && <MoverStat label="Top gainer · 24h" asset={gainer} />}
      {loser && <MoverStat label="Top loser · 24h" asset={loser} />}
      <Card size="sm" className="px-4">
        <p className="text-xs font-medium text-muted-foreground">
          Market breadth · 24h
        </p>
        <p className="figure text-xl font-semibold">
          {up} up <span className="text-muted-foreground">/</span>{" "}
          {assets.length - up} down
        </p>
        <div
          className="flex h-1.5 overflow-hidden rounded-full bg-loss/70"
          role="img"
          aria-label={`${up} of ${assets.length} coins are up today`}
        >
          <div
            className="bg-gain"
            style={{ width: `${(up / Math.max(assets.length, 1)) * 100}%` }}
          />
        </div>
      </Card>
    </div>
  );
}

function MoverStat({ label, asset }: { label: string; asset: AssetQuote }) {
  return (
    <Card
      size="sm"
      className="relative px-4 transition-colors hover:bg-accent/40"
    >
      <p className="text-xs font-medium text-muted-foreground">{label}</p>
      <Link
        href={`/markets/${asset.symbol}`}
        className="flex items-center gap-2.5 after:absolute after:inset-0"
      >
        <CoinIcon symbol={asset.symbol} imageUrl={asset.imageUrl} size={28} />
        <span className="font-semibold">{asset.symbol}</span>
        <span className="figure text-sm text-muted-foreground">
          {formatPrice(asset.price)}
        </span>
        <ChangePill value={asset.change24hPercent} className="ml-auto" />
      </Link>
    </Card>
  );
}
