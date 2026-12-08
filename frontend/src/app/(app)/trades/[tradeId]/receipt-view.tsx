"use client";

import type { ReactNode } from "react";
import Link from "next/link";
import { CircleCheckIcon, SearchXIcon } from "lucide-react";
import { DisclaimerBanner } from "@/components/disclaimer-banner";
import { LoadError } from "@/components/market/load-error";
import { Button } from "@/components/ui/button";
import {
  Card,
  CardContent,
  CardDescription,
  CardFooter,
  CardHeader,
  CardTitle,
} from "@/components/ui/card";
import { Skeleton } from "@/components/ui/skeleton";
import { useTrade, type TradeReceipt } from "@/lib/api/trade";
import {
  formatDateTime,
  formatMoney,
  formatPrice,
  formatQuantity,
} from "@/lib/format";

/** Trade receipt (FR-08, T14). Reloadable: it is read back from GET /trades/{id}. */
export function ReceiptView({ tradeId }: { tradeId: string }) {
  const trade = useTrade(tradeId);

  if (trade.error?.status === 404 || trade.error?.status === 400) {
    return (
      <Card className="mx-auto mt-8 max-w-md text-center">
        <CardHeader className="items-center">
          <SearchXIcon
            aria-hidden
            className="mx-auto size-8 text-muted-foreground"
          />
          <CardTitle>Receipt not found</CardTitle>
          <CardDescription>
            This trade does not exist or belongs to another account.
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

  return (
    <div className="mx-auto flex w-full max-w-lg flex-col gap-4">
      {trade.error && !trade.data ? (
        <LoadError
          error={trade.error}
          onRetry={trade.reload}
          what="this receipt"
        />
      ) : trade.data ? (
        <Receipt trade={trade.data} />
      ) : (
        <Skeleton className="h-96" />
      )}
    </div>
  );
}

function Receipt({ trade }: { trade: TradeReceipt }) {
  const buy = trade.side === "BUY";
  return (
    <Card>
      <CardHeader className="items-center text-center">
        <CircleCheckIcon aria-hidden className="mx-auto size-10 text-gain" />
        <CardTitle className="text-xl">
          {buy ? "Bought" : "Sold"} {formatQuantity(trade.quantity)}{" "}
          {trade.symbol}
        </CardTitle>
        <CardDescription>
          Practice order filled {formatDateTime(trade.executedAt)}
        </CardDescription>
      </CardHeader>
      <CardContent className="flex flex-col gap-4">
        <dl className="divide-y rounded-lg border text-sm">
          <Row label="Order">
            {buy ? "Buy" : "Sell"} {trade.symbol}
          </Row>
          <Row label="Quantity">
            {formatQuantity(trade.quantity)} {trade.symbol}
          </Row>
          <Row label="Price">{formatPrice(trade.price)}</Row>
          <Row label={buy ? "Total cost" : "You received"} strong>
            {formatMoney(trade.total)}
          </Row>
          <Row label="Fees">{formatMoney(trade.fee)}</Row>
          <Row label="Cash after">{formatMoney(trade.cashAfter)}</Row>
          <Row label={`${trade.symbol} after`}>
            {formatQuantity(trade.holdingAfter)} {trade.symbol}
          </Row>
          <Row label="Receipt ID">
            <span className="font-mono text-xs break-all">{trade.id}</span>
          </Row>
        </dl>
        {trade.conversionId && (
          <p className="rounded-lg bg-muted p-3 text-xs text-muted-foreground">
            This {buy ? "buy" : "sale"} is one half of a coin conversion
            {buy ? "; its total includes the conversion fee" : ""}.{" "}
            <Link
              href={`/trades/conversions/${trade.conversionId}`}
              className="font-medium text-foreground underline underline-offset-4"
            >
              View the conversion
            </Link>
          </p>
        )}
        <DisclaimerBanner />
      </CardContent>
      <CardFooter className="flex flex-wrap gap-2">
        <Button asChild className="flex-1">
          <Link href={`/markets/${trade.symbol}`}>
            Trade {trade.symbol} again
          </Link>
        </Button>
        <Button asChild variant="outline" className="flex-1">
          <Link href="/dashboard">Go to dashboard</Link>
        </Button>
      </CardFooter>
    </Card>
  );
}

function Row({
  label,
  strong,
  children,
}: {
  label: string;
  strong?: boolean;
  children: ReactNode;
}) {
  return (
    <div className="flex items-start justify-between gap-4 px-3 py-2">
      <dt className="text-muted-foreground">{label}</dt>
      <dd
        className={
          strong ? "figure text-right font-semibold" : "figure text-right"
        }
      >
        {children}
      </dd>
    </div>
  );
}
