"use client";

import Link from "next/link";
import { ReceiptTextIcon } from "lucide-react";
import { EmptyState } from "@/components/empty-state";
import { trendColor } from "@/components/market/change-pill";
import { CoinIcon } from "@/components/market/coin-icon";
import { FreshnessBadge } from "@/components/market/freshness-badge";
import { LoadError } from "@/components/market/load-error";
import { PageHeader } from "@/components/page-header";
import {
  AllocationCard,
  HoldingsCard,
  PerformanceCard,
} from "@/components/portfolio/portfolio-cards";
import { Badge } from "@/components/ui/badge";
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/components/ui/card";
import { Skeleton } from "@/components/ui/skeleton";
import { useMarketAssets, type AssetQuote } from "@/lib/api/market";
import {
  usePortfolio,
  useRecentTrades,
  type TradeSummary,
  totalUnrealizedPnl,
} from "@/lib/api/portfolio";
import {
  formatDateTime,
  formatMoney,
  formatPrice,
  formatQuantity,
  formatSignedMoney,
} from "@/lib/format";
import { groupTrades, type HistoryRow } from "@/lib/trade-history";
import { cn } from "@/lib/utils";

export function PortfolioView() {
  const portfolio = usePortfolio();
  const market = useMarketAssets();
  const p = portfolio.data;

  return (
    <div className="flex flex-col gap-6">
      <PageHeader
        title="Portfolio"
        description="Your practice holdings, cash and trades."
      >
        {p && <FreshnessBadge freshness={p.freshness} />}
      </PageHeader>

      <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
        <Kpi label="Total value" value={p && formatMoney(p.totalValue)} />
        <Kpi label="Cash" value={p && formatMoney(p.cashBalance)} />
        <Kpi label="Coin value" value={p && formatMoney(p.holdingsValue)} />
        <Kpi
          label="Unrealized P&L"
          value={p && formatSignedMoney(totalUnrealizedPnl(p))}
          className={p ? trendColor(totalUnrealizedPnl(p)) : undefined}
        />
      </div>

      <div className="grid gap-4 lg:grid-cols-3">
        <PerformanceCard className="lg:col-span-2" />
        <AllocationCard portfolio={portfolio} />
      </div>

      <HoldingsCard portfolio={portfolio} assets={market.data?.assets} />
      <RecentTrades assets={market.data?.assets} />
    </div>
  );
}

function Kpi({
  label,
  value,
  className,
}: {
  label: string;
  value: string | undefined;
  className?: string;
}) {
  return (
    <Card size="sm" className="px-4">
      <span className="text-xs font-medium text-muted-foreground">{label}</span>
      {value ? (
        <div
          className={cn(
            "figure text-2xl font-semibold tracking-tight",
            className,
          )}
        >
          {value}
        </div>
      ) : (
        <Skeleton className="h-8 w-32" />
      )}
    </Card>
  );
}

/** The last 10 trades, each linking to its receipt (FR-08). */
function RecentTrades({ assets }: { assets: AssetQuote[] | undefined }) {
  const trades = useRecentTrades(10);
  const items = trades.data?.items;
  const image = (symbol: string) =>
    assets?.find((a) => a.symbol === symbol)?.imageUrl;
  return (
    <Card>
      <CardHeader>
        <CardTitle>Recent trades</CardTitle>
        <CardDescription>
          {trades.data && trades.data.totalItems > 10
            ? `Your latest 10 of ${trades.data.totalItems} practice trades`
            : "Your practice trades, newest first"}
        </CardDescription>
      </CardHeader>
      <CardContent>
        {trades.error && !trades.data ? (
          <LoadError
            error={trades.error}
            onRetry={trades.reload}
            what="your trades"
          />
        ) : !items ? (
          <Skeleton className="h-32 rounded-xl" />
        ) : items.length === 0 ? (
          <EmptyState
            icon={<ReceiptTextIcon aria-hidden className="size-5" />}
            title="No trades yet"
            description="Each buy, sell and conversion you make shows up here with its receipt."
          />
        ) : (
          <ul className="-mx-2 flex flex-col">
            {groupTrades(items).map((row) =>
              row.kind === "trade" ? (
                <TradeRow key={row.trade.id} t={row.trade} image={image} />
              ) : (
                <ConversionRow key={row.conversionId} row={row} image={image} />
              ),
            )}
          </ul>
        )}
      </CardContent>
    </Card>
  );
}

type ImageFor = (symbol: string) => string | null | undefined;

function TradeRow({ t, image }: { t: TradeSummary; image: ImageFor }) {
  return (
    <li>
      <Link
        href={`/trades/${t.id}`}
        className="flex items-center gap-3 rounded-lg px-2 py-2 transition-colors hover:bg-accent/50"
      >
        <CoinIcon symbol={t.symbol} imageUrl={image(t.symbol)} size={28} />
        <span className="min-w-0 flex-1">
          <span className="flex items-center gap-2 text-sm font-medium">
            {t.side === "BUY" ? "Bought" : "Sold"} {formatQuantity(t.quantity)}{" "}
            {t.symbol}
            <Badge variant={t.side === "BUY" ? "secondary" : "outline"}>
              {t.side === "BUY" ? "Buy" : "Sell"}
            </Badge>
          </span>
          <span className="block truncate text-xs text-muted-foreground">
            {formatDateTime(t.executedAt)} at {formatPrice(t.price)}
          </span>
        </span>
        <span className="figure text-sm font-medium">
          {t.side === "BUY" ? "-" : "+"}
          {formatMoney(t.total)}
        </span>
      </Link>
    </li>
  );
}

/** Both legs of a conversion as one row, linking to the conversion receipt (F8). */
function ConversionRow({
  row,
  image,
}: {
  row: Extract<HistoryRow, { kind: "conversion" }>;
  image: ImageFor;
}) {
  const { sell, buy } = row;
  const first = buy ?? sell;
  if (!first) return null;
  return (
    <li>
      <Link
        href={`/trades/conversions/${row.conversionId}`}
        className="flex items-center gap-3 rounded-lg px-2 py-2 transition-colors hover:bg-accent/50"
      >
        <CoinIcon
          symbol={buy?.symbol ?? first.symbol}
          imageUrl={image(buy?.symbol ?? first.symbol)}
          size={28}
        />
        <span className="min-w-0 flex-1">
          <span className="flex flex-wrap items-center gap-x-2 text-sm font-medium">
            Converted{" "}
            {sell ? `${formatQuantity(sell.quantity)} ${sell.symbol}` : "coins"}{" "}
            to{" "}
            {buy
              ? `${formatQuantity(buy.quantity)} ${buy.symbol}`
              : "another coin"}
            <Badge variant="outline">Convert</Badge>
          </span>
          <span className="block truncate text-xs text-muted-foreground">
            {formatDateTime(first.executedAt)}
            {buy && ` · fee ${formatMoney(buy.fee)}`}
          </span>
        </span>
        <span className="figure text-sm font-medium text-muted-foreground">
          {formatMoney("0.00")}
        </span>
      </Link>
    </li>
  );
}
