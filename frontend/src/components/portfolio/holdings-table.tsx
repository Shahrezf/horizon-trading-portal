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

type Images = Record<string, string | null | undefined>;

/**
 * Holdings valued at current prices (FR-04). Larger names and figures, taller rows and
 * tabular numbers so the columns line up (G7). Columns follow the card's own width (a
 * container query), not the window's, because the sidebar takes part of the screen. In a
 * narrow card each coin is a card instead. The whole row or card opens the coin page.
 */
export function HoldingsTable({
  holdings,
  images = {},
}: {
  holdings: Holding[];
  /** Coin logos by symbol, from the market list when it has loaded. */
  images?: Images;
}) {
  return (
    <div className="@container">
      <ul className="flex flex-col gap-2 px-4 @lg:hidden">
        {holdings.map((h) => (
          <HoldingCard key={h.symbol} holding={h} images={images} />
        ))}
      </ul>
      <Table className="hidden @lg:table">
        <TableHeader>
          <TableRow className="hover:bg-transparent">
            <TableHead className="h-11 pl-4 text-sm">Coin</TableHead>
            <TableHead className="h-11 text-right text-sm">Quantity</TableHead>
            <TableHead className="hidden h-11 text-right text-sm @2xl:table-cell">
              Price
            </TableHead>
            <TableHead className="hidden h-11 text-right text-sm @3xl:table-cell">
              Avg. cost
            </TableHead>
            <TableHead className="h-11 text-right text-sm">Value</TableHead>
            <TableHead className="h-11 pr-4 text-right text-sm">
              Profit / loss
            </TableHead>
          </TableRow>
        </TableHeader>
        <TableBody>
          {holdings.map((h) => (
            <TableRow key={h.symbol} className="group relative">
              <TableCell className="py-3.5 pl-4">
                <Link
                  href={`/markets/${h.symbol}`}
                  className="flex items-center gap-3 after:absolute after:inset-0 focus-visible:outline-none"
                >
                  <CoinIcon
                    symbol={h.symbol}
                    imageUrl={images[h.symbol]}
                    size={36}
                  />
                  <span className="min-w-0">
                    <span className="block text-base font-semibold group-hover:text-primary">
                      {h.name}
                    </span>
                    <span className="block text-sm text-muted-foreground">
                      {h.symbol}
                    </span>
                  </span>
                </Link>
              </TableCell>
              <TableCell className="figure py-3.5 text-right text-base">
                {formatQuantity(h.quantity)}
              </TableCell>
              <TableCell className="figure hidden py-3.5 text-right text-base @2xl:table-cell">
                {formatPrice(h.price)}
              </TableCell>
              <TableCell className="figure hidden py-3.5 text-right text-base text-muted-foreground @3xl:table-cell">
                {formatPrice(h.averageCost)}
              </TableCell>
              <TableCell className="figure py-3.5 text-right text-base font-semibold">
                {formatMoney(h.value)}
              </TableCell>
              <TableCell
                className={cn(
                  "figure py-3.5 pr-4 text-right text-base font-medium",
                  trendColor(h.unrealizedPnl),
                )}
              >
                {formatSignedMoney(h.unrealizedPnl)}
              </TableCell>
            </TableRow>
          ))}
        </TableBody>
      </Table>
    </div>
  );
}

function HoldingCard({
  holding: h,
  images,
}: {
  holding: Holding;
  images: Images;
}) {
  return (
    <li>
      <Link
        href={`/markets/${h.symbol}`}
        className="flex flex-col gap-3 rounded-xl border bg-background/40 p-4 transition-colors hover:border-primary/40 focus-visible:ring-2 focus-visible:ring-ring focus-visible:outline-none"
      >
        <div className="flex items-center gap-3">
          <CoinIcon symbol={h.symbol} imageUrl={images[h.symbol]} size={36} />
          <span className="min-w-0 flex-1">
            <span className="block truncate text-base font-semibold">
              {h.name}
            </span>
            <span className="block text-sm text-muted-foreground">
              {h.symbol}
            </span>
          </span>
          <span className="text-right">
            <span className="figure block text-base font-semibold">
              {formatMoney(h.value)}
            </span>
            <span
              className={cn(
                "figure block text-sm font-medium",
                trendColor(h.unrealizedPnl),
              )}
            >
              {formatSignedMoney(h.unrealizedPnl)}
            </span>
          </span>
        </div>
        <dl className="grid grid-cols-3 gap-2 text-sm">
          <Stat label="Quantity" value={formatQuantity(h.quantity)} />
          <Stat label="Price" value={formatPrice(h.price)} />
          <Stat label="Avg. cost" value={formatPrice(h.averageCost)} />
        </dl>
      </Link>
    </li>
  );
}

function Stat({ label, value }: { label: string; value: string }) {
  return (
    <div className="min-w-0">
      <dt className="text-xs text-muted-foreground">{label}</dt>
      <dd className="figure truncate">{value}</dd>
    </div>
  );
}
