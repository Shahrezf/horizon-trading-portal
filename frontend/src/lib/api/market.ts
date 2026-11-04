"use client";

import type { components } from "./schema";
import { useApi } from "./use-api";

export type AssetQuote = components["schemas"]["AssetQuote"];
export type AssetList = components["schemas"]["AssetList"];
export type AssetDetail = components["schemas"]["AssetDetail"];
export type OhlcSeries = components["schemas"]["OhlcSeries"];
export type Candle = components["schemas"]["Candle"];
export type Freshness = components["schemas"]["Freshness"];

/** Chart ranges the backend offers (docs/openapi.yaml getAssetOhlc). */
export const RANGES = [
  { days: 1, label: "1D" },
  { days: 7, label: "7D" },
  { days: 30, label: "1M" },
  { days: 90, label: "3M" },
] as const;
export type RangeDays = (typeof RANGES)[number]["days"];

// The backend refreshes prices from CoinGecko every 2 minutes at most; polling every
// minute just picks that up promptly.
const PRICE_REFRESH_MS = 60_000;

export function useMarketAssets() {
  return useApi<AssetList>("/market/assets", { refreshMs: PRICE_REFRESH_MS });
}

export function useAsset(symbol: string | null) {
  return useApi<AssetDetail>(
    symbol ? `/market/assets/${encodeURIComponent(symbol)}` : null,
    { refreshMs: PRICE_REFRESH_MS },
  );
}

export function useOhlc(symbol: string | null, days: RangeDays) {
  return useApi<OhlcSeries>(
    symbol
      ? `/market/assets/${encodeURIComponent(symbol)}/ohlc?days=${days}`
      : null,
  );
}

/**
 * Decimal string to a JS number, for drawing charts only. Displayed figures always go
 * through lib/format.ts on the original string, so no precision is lost on screen.
 */
export function toChartNumber(value: string): number {
  return Number(value);
}
