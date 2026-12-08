import type { Freshness } from "@/lib/api/market";

/**
 * Which state the price chip shows (NFR-05, TC012, TC026). Offline sample prices win over
 * everything, then stale (trading is paused). A cached answer or a saved snapshot was served
 * because CoinGecko failed, so it shows as delayed rather than live.
 */
export type FreshnessState = "live" | "cached" | "stale" | "offline";

export function freshnessState(
  f: Pick<Freshness, "source" | "stale">,
): FreshnessState {
  if (f.source === "mock") return "offline";
  if (f.stale) return "stale";
  if (f.source === "cache" || f.source === "snapshot") return "cached";
  return "live";
}
