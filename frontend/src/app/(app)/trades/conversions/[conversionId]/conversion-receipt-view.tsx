"use client";

import Link from "next/link";
import { CircleCheckIcon, SearchXIcon } from "lucide-react";
import { DisclaimerBanner } from "@/components/disclaimer-banner";
import { LoadError } from "@/components/market/load-error";
import { FxRow, Row } from "@/components/trade/trade-controls";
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
import { useConversion, type ConversionReceipt } from "@/lib/api/trade";
import {
  formatDateTime,
  formatMoney,
  formatPrice,
  formatQuantity,
} from "@/lib/format";

/** Conversion receipt (F8, FR-08). Reloadable: read back from GET /trades/conversions/{id}. */
export function ConversionReceiptView({
  conversionId,
}: {
  conversionId: string;
}) {
  const conversion = useConversion(conversionId);

  if (conversion.error?.status === 404 || conversion.error?.status === 400) {
    return (
      <Card className="mx-auto mt-8 max-w-md text-center">
        <CardHeader className="items-center">
          <SearchXIcon
            aria-hidden
            className="mx-auto size-8 text-muted-foreground"
          />
          <CardTitle>Receipt not found</CardTitle>
          <CardDescription>
            This conversion does not exist or belongs to another account.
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
      {conversion.error && !conversion.data ? (
        <LoadError
          error={conversion.error}
          onRetry={conversion.reload}
          what="this receipt"
        />
      ) : conversion.data ? (
        <Receipt c={conversion.data} />
      ) : (
        <Skeleton className="h-96" />
      )}
    </div>
  );
}

function Receipt({ c }: { c: ConversionReceipt }) {
  const { fromSymbol: a, toSymbol: b } = c;
  return (
    <Card>
      <CardHeader className="items-center text-center">
        <CircleCheckIcon aria-hidden className="mx-auto size-10 text-gain" />
        <CardTitle className="text-xl">
          Converted {formatQuantity(c.fromQuantity)} {a} to{" "}
          {formatQuantity(c.toQuantity)} {b}
        </CardTitle>
        <CardDescription>
          Practice conversion filled {formatDateTime(c.executedAt)}
        </CardDescription>
      </CardHeader>
      <CardContent className="flex flex-col gap-4">
        <dl className="divide-y rounded-lg border text-sm">
          <Row label={`Sold ${a}`}>
            <Link
              href={`/trades/${c.sellTradeId}`}
              className="underline-offset-4 hover:underline"
            >
              {formatQuantity(c.fromQuantity)} {a} at {formatPrice(c.fromPrice)}
            </Link>
          </Row>
          <Row label={`Bought ${b}`}>
            <Link
              href={`/trades/${c.buyTradeId}`}
              className="underline-offset-4 hover:underline"
            >
              {formatQuantity(c.toQuantity)} {b} at {formatPrice(c.toPrice)}
            </Link>
          </Row>
          <Row label="Rate">
            1 {a} = {formatQuantity(c.rate)} {b}
          </Row>
          <Row label="Value">{formatMoney(c.proceeds)}</Row>
          <Row label={`Fee (${c.feePercent}%)`}>−{formatMoney(c.fee)}</Row>
          <Row label="You received" strong>
            {formatQuantity(c.toQuantity)} {b}
          </Row>
          <Row label={`${a} after`}>
            {formatQuantity(c.fromHoldingAfter)} {a}
          </Row>
          <Row label={`${b} after`}>
            {formatQuantity(c.toHoldingAfter)} {b}
          </Row>
          <FxRow fxRate={c.fxRate} />
          <Row label="Receipt ID">
            <span className="font-mono text-xs break-all">{c.id}</span>
          </Row>
        </dl>
        <p className="text-xs text-muted-foreground">
          Your cash did not change: the {a} sale paid for the {b}, less the fee.
        </p>
        <DisclaimerBanner />
      </CardContent>
      <CardFooter className="flex flex-wrap gap-2">
        <Button asChild className="flex-1">
          <Link href={`/markets/${b}`}>View {b}</Link>
        </Button>
        <Button asChild variant="outline" className="flex-1">
          <Link href="/portfolio">Go to portfolio</Link>
        </Button>
      </CardFooter>
    </Card>
  );
}
