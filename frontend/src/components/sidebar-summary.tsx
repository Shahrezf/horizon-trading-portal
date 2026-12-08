"use client";

import Link from "next/link";
import { ChangePill } from "@/components/market/change-pill";
import { Skeleton } from "@/components/ui/skeleton";
import { useMarketAssets } from "@/lib/api/market";
import { usePortfolio } from "@/lib/api/portfolio";
import { formatClock, formatMoney, formatPrice } from "@/lib/format";

const MARKET_NOW = ["BTC", "ETH"];

/**
 * Fills the space under the sidebar links (R2-16): the user's cash and coin value (FR-04)
 * and BTC and ETH right now (FR-05). Uses the same endpoints as the pages, which the
 * backend caches, so it adds no CoinGecko calls. Hides a block it cannot load.
 */
export function SidebarSummary() {
  const portfolio = usePortfolio();
  const market = useMarketAssets();
  const p = portfolio.data;
  const coins = market.data?.assets.filter((a) =>
    MARKET_NOW.includes(a.symbol),
  );

  return (
    <div className="flex flex-col gap-3">
      {!portfolio.error && (
        <Section title="Your practice account">
          <Row label="Cash" value={p && formatMoney(p.cashBalance)} />
          <Row label="Coin value" value={p && formatMoney(p.holdingsValue)} />
          <Row label="Total" value={p && formatMoney(p.totalValue)} strong />
        </Section>
      )}
      {!market.error && (
        <Section title="Market now">
          {!coins
            ? MARKET_NOW.map((s) => <Row key={s} label={s} value={undefined} />)
            : coins.map((a) => (
                <Link
                  key={a.symbol}
                  href={`/markets/${a.symbol}`}
                  className="-mx-1.5 flex items-center justify-between gap-2 rounded-md px-1.5 py-0.5 text-sm transition-colors hover:bg-sidebar-accent/60"
                >
                  <span className="font-medium">{a.symbol}</span>
                  <span className="flex items-center gap-1.5">
                    <span className="figure">{formatPrice(a.price)}</span>
                    <ChangePill value={a.change24hPercent} />
                  </span>
                </Link>
              ))}
          {market.data && (
            <p className="pt-1 text-xs text-muted-foreground">
              Updated {formatClock(market.data.freshness.asOf)}
            </p>
          )}
        </Section>
      )}
    </div>
  );
}

function Section({
  title,
  children,
}: {
  title: string;
  children: React.ReactNode;
}) {
  return (
    <section className="flex flex-col gap-1.5 rounded-xl border bg-background/40 p-3">
      <h2 className="text-[0.7rem] font-semibold tracking-wider text-muted-foreground uppercase">
        {title}
      </h2>
      {children}
    </section>
  );
}

function Row({
  label,
  value,
  strong = false,
}: {
  label: string;
  value: string | undefined;
  strong?: boolean;
}) {
  return (
    <div className="flex items-center justify-between gap-2 text-sm">
      <span className="text-muted-foreground">{label}</span>
      {value === undefined ? (
        <Skeleton className="h-4 w-20" />
      ) : (
        <span className={strong ? "figure font-semibold" : "figure"}>
          {value}
        </span>
      )}
    </div>
  );
}
