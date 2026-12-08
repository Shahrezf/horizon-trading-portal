"use client";

import { api } from "./client";
import type { components } from "./schema";
import { useApi } from "./use-api";

export type Watchlist = components["schemas"]["Watchlist"];

/** The tickers the user follows, in the order they were added (FR-09). */
export function useWatchlist() {
  return useApi<Watchlist>("/watchlist");
}

/** Adds a coin. Adding one that is already there changes nothing. */
export function addToWatchlist(symbol: string) {
  return api.put<Watchlist>(`/watchlist/${encodeURIComponent(symbol)}`);
}

/** Removes a coin. Removing one that is not there changes nothing. */
export function removeFromWatchlist(symbol: string) {
  return api.delete<Watchlist>(`/watchlist/${encodeURIComponent(symbol)}`);
}
