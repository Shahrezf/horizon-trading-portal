import { CloudOffIcon, RefreshCwIcon, TriangleAlertIcon } from "lucide-react";
import type { Freshness } from "@/lib/api/market";
import { formatClock } from "@/lib/format";
import { freshnessState } from "@/lib/freshness";
import { cn } from "@/lib/utils";

const AMBER =
  "border-amber-300 bg-amber-50 text-amber-800 dark:border-amber-700/60 dark:bg-amber-950/40 dark:text-amber-300";

/**
 * Where prices came from (NFR-05). A solid chip says "Prices live" or "Prices delayed" with the
 * update time, and its refresh icon turns once each time new prices arrive. Stale and offline
 * sample prices are called out in amber so nobody mistakes them for live prices (TC012, TC026).
 */
export function FreshnessBadge({
  freshness,
  className,
}: {
  freshness: Freshness;
  className?: string;
}) {
  const time = formatClock(freshness.asOf);

  switch (freshnessState(freshness)) {
    case "offline":
      return (
        <Chip
          className={cn(AMBER, className)}
          title="CoinGecko is unreachable, so these are generated sample prices."
        >
          <CloudOffIcon aria-hidden className="size-3.5" />
          Offline sample prices
        </Chip>
      );
    case "stale":
      return (
        <Chip
          className={cn(AMBER, className)}
          title="Prices are more than 10 minutes old. Trading is paused until they refresh."
        >
          <TriangleAlertIcon aria-hidden className="size-3.5" />
          Prices delayed · as of {time}
        </Chip>
      );
    case "cached":
      return (
        <Chip
          className={cn(AMBER, className)}
          title="CoinGecko did not answer the last refresh, so these are the last prices we got."
        >
          <RefreshIcon asOf={freshness.asOf} />
          Prices delayed · Updated {time}
        </Chip>
      );
    case "live":
      return (
        <Chip
          className={cn(
            "border-gain/30 bg-gain-soft text-gain dark:border-gain/40",
            className,
          )}
          title="Prices from CoinGecko, refreshed every 2 minutes."
        >
          <RefreshIcon asOf={freshness.asOf} />
          Prices live · Updated {time}
        </Chip>
      );
  }
}

/** Keyed on the update time, so it remounts and turns once whenever new prices arrive. */
function RefreshIcon({ asOf }: { asOf: string }) {
  return (
    <RefreshCwIcon
      key={asOf}
      aria-hidden
      className="size-3.5 animate-[spin_0.8s_ease-out_1] motion-reduce:animate-none"
    />
  );
}

function Chip({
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
        "inline-flex h-6 items-center gap-1.5 rounded-full border px-2.5 text-xs font-medium",
        className,
      )}
    >
      {children}
    </span>
  );
}
