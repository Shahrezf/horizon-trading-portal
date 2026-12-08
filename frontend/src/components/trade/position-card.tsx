import type { ReactNode } from "react";
import { CoinsIcon } from "lucide-react";
import { ChangePill, trendColor } from "@/components/market/change-pill";
import { LoadError } from "@/components/market/load-error";
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/components/ui/card";
import { Skeleton } from "@/components/ui/skeleton";
import type { ApiState } from "@/lib/api/use-api";
import type { Portfolio } from "@/lib/api/portfolio";
import {
  formatMoney,
  formatPrice,
  formatQuantity,
  formatSignedMoney,
} from "@/lib/format";

type Holding = Portfolio["holdings"][number];

function cents(value: string) {
  return Math.round(Number(value) * 100);
}

/**
 * Unrealized P&L as a percent of what the coins cost (value minus P&L), e.g. "12.34".
 * Display only, from the backend's own figures; undefined when the cost is zero.
 */
export function pnlPercent(holding: Holding): string | undefined {
  const pnl = cents(holding.unrealizedPnl);
  const cost = cents(holding.value) - pnl;
  return cost > 0 ? ((pnl / cost) * 100).toFixed(2) : undefined;
}

/** This holding's share of the total portfolio value, in percent, e.g. "8.5". */
export function portfolioShare(
  holding: Holding,
  portfolio: Portfolio,
): string | undefined {
  const total = cents(portfolio.totalValue);
  return total > 0
    ? ((cents(holding.value) / total) * 100).toFixed(1)
    : undefined;
}

/**
 * "Your position" on the coin page (F1, FR-04): what the user holds of this coin, its
 * value at the current price, average cost, unrealized P&L and share of the portfolio.
 * Comes from GET /portfolio, which the page already loads for the trade panel.
 */
export function PositionCard({
  symbol,
  portfolio,
}: {
  symbol: string;
  portfolio: ApiState<Portfolio>;
}) {
  const p = portfolio.data;
  const holding = p?.holdings.find((h) => h.symbol === symbol);
  const noWallet =
    portfolio.error?.code === "ACCOUNT_NOT_FOUND" ||
    portfolio.error?.status === 404;

  return (
    <Card>
      <CardHeader>
        <CardTitle>Your position</CardTitle>
        {holding && p && (
          <CardDescription>
            Valued at {formatPrice(holding.price)} per {symbol}
          </CardDescription>
        )}
      </CardHeader>
      <CardContent>
        {portfolio.loading ? (
          <div className="flex flex-col gap-3">
            <Skeleton className="h-8 w-40" />
            <Skeleton className="h-10" />
          </div>
        ) : holding && p ? (
          <HoldingDetails holding={holding} portfolio={p} />
        ) : p || noWallet ? (
          <p className="flex items-start gap-2 text-sm text-muted-foreground">
            <CoinsIcon aria-hidden className="mt-0.5 size-4 shrink-0" />
            <span>
              You don&apos;t own any {symbol} yet.
              {p && (
                <>
                  {" "}
                  You have{" "}
                  <span className="figure font-medium text-foreground">
                    {formatMoney(p.cashBalance)}
                  </span>{" "}
                  in cash to buy with.
                </>
              )}
            </span>
          </p>
        ) : portfolio.error ? (
          <LoadError
            error={portfolio.error}
            onRetry={portfolio.reload}
            what="your position"
          />
        ) : null}
      </CardContent>
    </Card>
  );
}

function HoldingDetails({
  holding,
  portfolio,
}: {
  holding: Holding;
  portfolio: Portfolio;
}) {
  const pct = pnlPercent(holding);
  const share = portfolioShare(holding, portfolio);
  return (
    <div className="flex flex-col gap-4">
      <div>
        <p className="figure text-2xl font-semibold tracking-tight">
          {formatMoney(holding.value)}
        </p>
        <p className="figure text-sm text-muted-foreground">
          {formatQuantity(holding.quantity)} {holding.symbol}
        </p>
      </div>
      <dl className="grid grid-cols-2 gap-x-4 gap-y-3">
        <Stat label="Avg. cost">{formatPrice(holding.averageCost)}</Stat>
        <Stat label="Share of portfolio">
          {share !== undefined ? `${share}%` : "—"}
        </Stat>
        <Stat label="Unrealized P&L" className="col-span-2">
          <span className="flex flex-wrap items-center gap-2">
            <span className={trendColor(holding.unrealizedPnl)}>
              {formatSignedMoney(holding.unrealizedPnl)}
            </span>
            {pct !== undefined && (
              <ChangePill value={pct} period="this holding" />
            )}
          </span>
        </Stat>
      </dl>
    </div>
  );
}

function Stat({
  label,
  className,
  children,
}: {
  label: string;
  className?: string;
  children: ReactNode;
}) {
  return (
    <div className={className}>
      <dt className="text-xs text-muted-foreground">{label}</dt>
      <dd className="figure font-medium">{children}</dd>
    </div>
  );
}
