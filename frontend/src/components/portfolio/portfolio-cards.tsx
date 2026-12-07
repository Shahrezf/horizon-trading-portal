"use client";

import Link from "next/link";
import { CoinsIcon, LineChartIcon } from "lucide-react";
import { EmptyState } from "@/components/empty-state";
import { LoadError } from "@/components/market/load-error";
import { AllocationChart } from "@/components/portfolio/allocation-chart";
import { HoldingsTable } from "@/components/portfolio/holdings-table";
import { PerformanceChart } from "@/components/portfolio/performance-chart";
import { Button } from "@/components/ui/button";
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/components/ui/card";
import { Skeleton } from "@/components/ui/skeleton";
import type { ApiState } from "@/lib/api/use-api";
import type { AssetQuote } from "@/lib/api/market";
import { usePortfolioHistory, type Portfolio } from "@/lib/api/portfolio";
import { cn } from "@/lib/utils";

/** Total value day by day (FR-04), rebuilt by the backend from the ledger and trades. */
export function PerformanceCard({ className }: { className?: string }) {
  const history = usePortfolioHistory();
  const points = history.data?.points;
  return (
    <Card className={className}>
      <CardHeader>
        <CardTitle>Portfolio performance</CardTitle>
        <CardDescription>Total value at the end of each day</CardDescription>
      </CardHeader>
      <CardContent>
        {history.error && !history.data ? (
          <LoadError
            error={history.error}
            onRetry={history.reload}
            what="your history"
          />
        ) : !points ? (
          <Skeleton className="h-56 rounded-xl" />
        ) : points.length < 2 ? (
          <EmptyState
            icon={<LineChartIcon aria-hidden className="size-5" />}
            title="Your history starts today"
            description="Come back tomorrow: this chart adds your portfolio's value at the end of each day, for the last 30 days."
          />
        ) : (
          <PerformanceChart points={points} />
        )}
      </CardContent>
    </Card>
  );
}

export function AllocationCard({
  portfolio,
  className,
}: {
  portfolio: ApiState<Portfolio>;
  className?: string;
}) {
  return (
    <Card className={className}>
      <CardHeader>
        <CardTitle>Allocation</CardTitle>
        <CardDescription>Share of portfolio value</CardDescription>
      </CardHeader>
      <CardContent>
        {portfolio.data ? (
          <AllocationChart portfolio={portfolio.data} />
        ) : portfolio.error ? (
          <LoadError
            error={portfolio.error}
            onRetry={portfolio.reload}
            what="your portfolio"
          />
        ) : (
          <Skeleton className="h-48 rounded-xl" />
        )}
      </CardContent>
    </Card>
  );
}

export function HoldingsCard({
  portfolio,
  assets,
  className,
}: {
  portfolio: ApiState<Portfolio>;
  /** For coin logos, when the market list has loaded. */
  assets: AssetQuote[] | undefined;
  className?: string;
}) {
  const holdings = portfolio.data?.holdings;
  const images = Object.fromEntries(
    (assets ?? []).map((a) => [a.symbol, a.imageUrl]),
  );
  return (
    <Card className={cn(holdings?.length ? "pb-2" : undefined, className)}>
      <CardHeader>
        <CardTitle>Holdings</CardTitle>
        <CardDescription>Valued at current prices</CardDescription>
      </CardHeader>
      <CardContent className={holdings?.length ? "px-0" : undefined}>
        {portfolio.error && !portfolio.data ? (
          <LoadError
            error={portfolio.error}
            onRetry={portfolio.reload}
            what="your holdings"
          />
        ) : !holdings ? (
          <Skeleton className="h-40 rounded-xl" />
        ) : holdings.length === 0 ? (
          <EmptyState
            icon={<CoinsIcon aria-hidden className="size-5" />}
            title="No coins yet"
            description="Your practice cash is ready. Pick a coin in the markets and buy your first one."
            action={
              <Button asChild size="sm" variant="outline">
                <Link href="/markets">Browse markets</Link>
              </Button>
            }
          />
        ) : (
          <HoldingsTable holdings={holdings} images={images} />
        )}
      </CardContent>
    </Card>
  );
}
