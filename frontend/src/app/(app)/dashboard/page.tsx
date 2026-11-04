import type { Metadata } from "next";
import { TrendingDownIcon, TrendingUpIcon } from "lucide-react";
import type { AssetQuote, Holding } from "@/lib/api/client";
import {
  formatMoney,
  formatPercent,
  formatPrice,
  formatQuantity,
  formatSignedMoney,
  isNegative,
} from "@/lib/format";
import { cn } from "@/lib/utils";
import { SampleDataBadge } from "@/components/sample-data-badge";
import {
  Card,
  CardAction,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/components/ui/card";
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from "@/components/ui/table";
import { DashboardGreeting } from "./dashboard-greeting";
import { SAMPLE_PORTFOLIO } from "./sample-portfolio";

export const metadata: Metadata = { title: "Dashboard · Horizon" };

/** Green for gains, red for losses. The sign is always shown too, so colour is never the only cue. */
function changeColor(value: string) {
  return isNegative(value)
    ? "text-red-600 dark:text-red-400"
    : "text-emerald-600 dark:text-emerald-400";
}

function SummaryCard({
  title,
  value,
  detail,
}: {
  title: string;
  value: string;
  detail: string;
}) {
  return (
    <Card>
      <CardHeader>
        <CardDescription>{title}</CardDescription>
        <CardAction>
          <SampleDataBadge />
        </CardAction>
        <CardTitle className="text-2xl font-semibold tabular-nums">
          {value}
        </CardTitle>
      </CardHeader>
      <CardContent className="text-muted-foreground">{detail}</CardContent>
    </Card>
  );
}

function HoldingsCard({ holdings }: { holdings: Holding[] }) {
  return (
    <Card className="lg:col-span-2">
      <CardHeader>
        <CardTitle>Holdings</CardTitle>
        <CardDescription>Valued at current prices (FR-04)</CardDescription>
        <CardAction>
          <SampleDataBadge />
        </CardAction>
      </CardHeader>
      <CardContent>
        <Table>
          <TableHeader>
            <TableRow>
              <TableHead>Asset</TableHead>
              <TableHead className="text-right">Quantity</TableHead>
              <TableHead className="text-right">Price</TableHead>
              <TableHead className="hidden text-right sm:table-cell">
                Avg. cost
              </TableHead>
              <TableHead className="text-right">Value</TableHead>
              <TableHead className="text-right">Unrealized P&amp;L</TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {holdings.map((h) => (
              <TableRow key={h.symbol}>
                <TableCell>
                  <div className="font-medium">{h.symbol}</div>
                  <div className="text-xs text-muted-foreground">{h.name}</div>
                </TableCell>
                <TableCell className="text-right tabular-nums">
                  {formatQuantity(h.quantity)}
                </TableCell>
                <TableCell className="text-right tabular-nums">
                  {formatPrice(h.price)}
                </TableCell>
                <TableCell className="hidden text-right tabular-nums sm:table-cell">
                  {formatPrice(h.averageCost)}
                </TableCell>
                <TableCell className="text-right font-medium tabular-nums">
                  {formatMoney(h.value)}
                </TableCell>
                <TableCell
                  className={cn(
                    "text-right tabular-nums",
                    changeColor(h.unrealizedPnl),
                  )}
                >
                  {formatSignedMoney(h.unrealizedPnl)}
                </TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>
      </CardContent>
    </Card>
  );
}

function WatchlistCard({ watchlist }: { watchlist: AssetQuote[] }) {
  return (
    <Card>
      <CardHeader>
        <CardTitle>Watchlist</CardTitle>
        <CardDescription>Editing arrives in v2 (FR-09)</CardDescription>
        <CardAction>
          <SampleDataBadge />
        </CardAction>
      </CardHeader>
      <CardContent>
        <ul className="divide-y">
          {watchlist.map((a) => {
            const Trend = isNegative(a.change24hPercent)
              ? TrendingDownIcon
              : TrendingUpIcon;
            return (
              <li
                key={a.symbol}
                className="flex items-center justify-between gap-4 py-2 first:pt-0 last:pb-0"
              >
                <div className="min-w-0">
                  <div className="font-medium">{a.symbol}</div>
                  <div className="truncate text-xs text-muted-foreground">
                    {a.name}
                  </div>
                </div>
                <div className="text-right tabular-nums">
                  <div>{formatPrice(a.price)}</div>
                  <div
                    className={cn(
                      "flex items-center justify-end gap-1 text-xs",
                      changeColor(a.change24hPercent),
                    )}
                  >
                    <Trend aria-hidden className="size-3" />
                    {formatPercent(a.change24hPercent)}
                    <span className="sr-only">in 24 hours</span>
                  </div>
                </div>
              </li>
            );
          })}
        </ul>
      </CardContent>
    </Card>
  );
}

export default function DashboardPage() {
  const portfolio = SAMPLE_PORTFOLIO;

  return (
    <div className="flex flex-col gap-6">
      <DashboardGreeting />
      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
        <SummaryCard
          title="Portfolio value"
          value={formatMoney(portfolio.totalValue)}
          detail="Cash plus holdings"
        />
        <SummaryCard
          title="Cash balance"
          value={formatMoney(portfolio.cashBalance)}
          detail="Available to trade"
        />
        <SummaryCard
          title="Holdings value"
          value={formatMoney(portfolio.holdingsValue)}
          detail={`${portfolio.holdings.length} assets`}
        />
      </div>
      <div className="grid gap-4 lg:grid-cols-3">
        <HoldingsCard holdings={portfolio.holdings} />
        <WatchlistCard watchlist={portfolio.watchlist} />
      </div>
    </div>
  );
}
