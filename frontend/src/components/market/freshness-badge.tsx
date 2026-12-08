import { CloudOffIcon, HistoryIcon, TriangleAlertIcon } from "lucide-react";
import type { Freshness } from "@/lib/api/market";
import { formatClock } from "@/lib/format";
import { cn } from "@/lib/utils";

/**
 * Where prices came from (NFR-05). Live shows a pulsing dot; cached, stale and
 * offline sample data are called out so nobody mistakes them for live prices (TC012, TC026).
 */
export function FreshnessBadge({
  freshness,
  className,
}: {
  freshness: Freshness;
  className?: string;
}) {
  const time = formatClock(freshness.asOf);

  if (freshness.source === "mock") {
    return (
      <Pill
        className={cn(
          "border-amber-300 text-amber-800 dark:border-amber-700 dark:text-amber-300",
          className,
        )}
        title="CoinGecko is unreachable, so these are generated sample prices."
      >
        <CloudOffIcon aria-hidden className="size-3.5" />
        Offline sample prices
      </Pill>
    );
  }
  if (freshness.stale) {
    return (
      <Pill
        className={cn(
          "border-amber-300 text-amber-800 dark:border-amber-700 dark:text-amber-300",
          className,
        )}
        title="Prices are more than 10 minutes old. Trading is paused until they refresh."
      >
        <TriangleAlertIcon aria-hidden className="size-3.5" />
        Stale · as of {time}
      </Pill>
    );
  }
  if (freshness.source === "cache") {
    return (
      <Pill
        className={className}
        title="CoinGecko did not answer the last refresh."
      >
        <HistoryIcon aria-hidden className="size-3.5" />
        Cached · {time}
      </Pill>
    );
  }
  return (
    <Pill
      className={className}
      title="Prices from CoinGecko, refreshed every 2 minutes."
    >
      <span aria-hidden className="relative flex size-2">
        <span className="live-ping absolute inline-flex size-full rounded-full bg-gain" />
        <span className="relative inline-flex size-2 rounded-full bg-gain" />
      </span>
      Live · {time}
    </Pill>
  );
}

function Pill({
  className,
  title,
  children,
}: {
  className?: string;
  title: string;
  children: React.ReactNode;
}) {
  return (
    <span
      title={title}
      className={cn(
        "inline-flex h-6 items-center gap-1.5 rounded-full border bg-card px-2.5 text-xs font-medium text-muted-foreground",
        className,
      )}
    >
      {children}
    </span>
  );
}
