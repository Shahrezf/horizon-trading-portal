import Link from "next/link";
import type { Holding } from "@/lib/api/client";
import { trendColor } from "@/components/market/change-pill";
import { CoinIcon } from "@/components/market/coin-icon";
import {
  formatMoney,
  formatPrice,
  formatQuantity,
  formatSignedMoney,
} from "@/lib/format";
import { cn } from "@/lib/utils";
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from "@/components/ui/table";

/** Holdings valued at current prices (FR-04). */
export function HoldingsTable({
  holdings,
  images = {},
}: {
  holdings: Holding[];
  /** Coin logos by symbol, from the market list when it has loaded. */
  images?: Record<string, string | null | undefined>;
}) {
  return (
    <Table>
      <TableHeader>
        <TableRow className="hover:bg-transparent">
          <TableHead className="pl-4">Asset</TableHead>
          <TableHead className="text-right">Quantity</TableHead>
          <TableHead className="hidden text-right md:table-cell">
            Price
          </TableHead>
          <TableHead className="hidden text-right lg:table-cell">
            Avg. cost
          </TableHead>
          <TableHead className="text-right">Value</TableHead>
          <TableHead className="pr-4 text-right">P&amp;L</TableHead>
        </TableRow>
      </TableHeader>
      <TableBody>
        {holdings.map((h) => (
          <TableRow key={h.symbol}>
            <TableCell className="pl-4">
              <Link
                href={`/markets/${h.symbol}`}
                className="flex items-center gap-3 hover:text-primary"
              >
                <CoinIcon
                  symbol={h.symbol}
                  imageUrl={images[h.symbol]}
                  size={28}
                />
                <span>
                  <span className="block font-medium">{h.symbol}</span>
                  <span className="block text-xs text-muted-foreground">
                    {h.name}
                  </span>
                </span>
              </Link>
            </TableCell>
            <TableCell className="figure text-right">
              {formatQuantity(h.quantity)}
            </TableCell>
            <TableCell className="figure hidden text-right md:table-cell">
              {formatPrice(h.price)}
            </TableCell>
            <TableCell className="figure hidden text-right text-muted-foreground lg:table-cell">
              {formatPrice(h.averageCost)}
            </TableCell>
            <TableCell className="figure text-right font-medium">
              {formatMoney(h.value)}
            </TableCell>
            <TableCell
              className={cn(
                "figure pr-4 text-right",
                trendColor(h.unrealizedPnl),
              )}
            >
              {formatSignedMoney(h.unrealizedPnl)}
            </TableCell>
          </TableRow>
        ))}
      </TableBody>
    </Table>
  );
}
