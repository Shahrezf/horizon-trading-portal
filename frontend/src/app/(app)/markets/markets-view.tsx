"use client";

import { useMemo, useState } from "react";
import Link from "next/link";
import {
  ArrowDownIcon,
  ArrowUpDownIcon,
  ArrowUpIcon,
  ChevronRightIcon,
  SearchIcon,
} from "lucide-react";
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
import { formatCompactMoney, formatPrice, isNegative } from "@/lib/format";
import { cn } from "@/lib/utils";

type SortKey = "rank" | "name" | "price" | "change" | "marketCap";
type Sort = { key: SortKey; dir: "asc" | "desc" };

/** Each column's first click: names A to Z, numbers biggest first. */
const FIRST_DIR: Record<SortKey, Sort["dir"]> = {
  rank: "asc",
  name: "asc",
  price: "desc",
  change: "desc",
  marketCap: "desc",
};

/** Display-only comparison; the figures themselves are shown from the API strings. */
function compare(a: Ranked, b: Ranked, key: SortKey): number {
  switch (key) {
    case "rank":
      return a.rank - b.rank;
    case "name":
      return a.asset.name.localeCompare(b.asset.name);
    case "price":
      return toChartNumber(a.asset.price) - toChartNumber(b.asset.price);
    case "change":
      return (
        toChartNumber(a.asset.change24hPercent) -
        toChartNumber(b.asset.change24hPercent)
      );
    case "marketCap":
      return (
        toChartNumber(a.asset.marketCap) - toChartNumber(b.asset.marketCap)
      );
  }
}

/** A coin with its place in the API's market-cap order, which # always shows. */
type Ranked = { asset: AssetQuote; rank: number };

export function MarketsView() {
  const { data, error, loading, reload } = useMarketAssets();
  const [query, setQuery] = useState("");
  const [sort, setSort] = useState<Sort>({ key: "rank", dir: "asc" });

  const assets = useMemo(() => {
    const q = query.trim().toLowerCase();
    const ranked: Ranked[] = (data?.assets ?? []).map((asset, i) => ({
      asset,
      rank: i + 1,
    }));
    const found = q
      ? ranked.filter(
          ({ asset: a }) =>
            a.symbol.toLowerCase().includes(q) ||
            a.name.toLowerCase().includes(q),
        )
      : ranked;
    const sign = sort.dir === "asc" ? 1 : -1;
    return [...found].sort(
      (a, b) => sign * compare(a, b, sort.key) || a.rank - b.rank,
    );
  }, [data, query, sort]);

  function sortBy(key: SortKey) {
    setSort((s) =>
      s.key === key
        ? { key, dir: s.dir === "asc" ? "desc" : "asc" }
        : { key, dir: FIRST_DIR[key] },
    );
  }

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
          <div>
            <h2 className="font-semibold">All coins</h2>
            <p className="text-sm text-muted-foreground">
              Select a coin to see its chart and trade it.
            </p>
          </div>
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
                  <SortHead
                    label="#"
                    title="Market cap rank"
                    sortKey="rank"
                    sort={sort}
                    onSort={sortBy}
                    className="w-14 pl-4"
                    align="right"
                  />
                  <SortHead
                    label="Coin"
                    sortKey="name"
                    sort={sort}
                    onSort={sortBy}
                  />
                  <SortHead
                    label="Price"
                    sortKey="price"
                    sort={sort}
                    onSort={sortBy}
                    align="right"
                  />
                  <SortHead
                    label="24h"
                    title="24 hour change"
                    sortKey="change"
                    sort={sort}
                    onSort={sortBy}
                    align="right"
                  />
                  <SortHead
                    label="Market cap"
                    sortKey="marketCap"
                    sort={sort}
                    onSort={sortBy}
                    align="right"
                    className="hidden md:table-cell"
                  />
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
                  : assets.map(({ asset, rank }) => (
                      <MarketRow key={asset.symbol} asset={asset} rank={rank} />
                    ))}
                {!loading && assets.length === 0 && (
                  <TableRow>
                    <TableCell
                      colSpan={7}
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
    <TableRow className="group relative cursor-pointer">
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
      <TableCell
        className="figure hidden text-right text-muted-foreground md:table-cell"
        title={asset.marketCap}
      >
        {formatCompactMoney(asset.marketCap)}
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
          className="size-4 transition-transform group-hover:translate-x-0.5 group-hover:text-primary"
        />
      </TableCell>
    </TableRow>
  );
}

/** A column header that sorts the table, with aria-sort for screen readers. */
function SortHead({
  label,
  title,
  sortKey,
  sort,
  onSort,
  align = "left",
  className,
}: {
  label: string;
  title?: string;
  sortKey: SortKey;
  sort: Sort;
  onSort: (key: SortKey) => void;
  align?: "left" | "right";
  className?: string;
}) {
  const active = sort.key === sortKey;
  const Icon = !active
    ? ArrowUpDownIcon
    : sort.dir === "asc"
      ? ArrowUpIcon
      : ArrowDownIcon;
  return (
    <TableHead
      className={cn(align === "right" && "text-right", className)}
      aria-sort={
        active ? (sort.dir === "asc" ? "ascending" : "descending") : "none"
      }
    >
      <button
        type="button"
        onClick={() => onSort(sortKey)}
        title={title ? `Sort by ${title.toLowerCase()}` : `Sort by ${label}`}
        className={cn(
          "inline-flex items-center gap-1 rounded hover:text-foreground focus-visible:ring-2 focus-visible:ring-ring/50 focus-visible:outline-none",
          align === "right" && "flex-row-reverse",
          active ? "text-foreground" : "text-muted-foreground",
        )}
      >
        {label}
        <Icon aria-hidden className={cn("size-3.5", !active && "opacity-50")} />
      </button>
    </TableHead>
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
      <TableCell className="hidden md:table-cell">
        <Skeleton className="ml-auto h-4 w-16" />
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
