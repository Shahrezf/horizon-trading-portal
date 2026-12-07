"use client";

import type { components } from "./schema";
import { useApi } from "./use-api";

export type Portfolio = components["schemas"]["Portfolio"];
export type PortfolioPoint = components["schemas"]["PortfolioPoint"];
export type PortfolioHistory = components["schemas"]["PortfolioHistory"];
export type TradePage = components["schemas"]["TradePage"];

// Prices behind the valuation refresh every 2 minutes at most, cash on each trade
const PORTFOLIO_REFRESH_MS = 60_000;

/** Cash, holdings at current prices, and total value (FR-04). */
export function usePortfolio() {
  return useApi<Portfolio>("/portfolio", { refreshMs: PORTFOLIO_REFRESH_MS });
}

/** Total value at the end of each of the last 30 days, oldest first. */
export function usePortfolioHistory() {
  return useApi<PortfolioHistory>("/portfolio/history", {
    refreshMs: PORTFOLIO_REFRESH_MS,
  });
}

/** The user's most recent trades, newest first. */
export function useRecentTrades(size = 10) {
  return useApi<TradePage>(`/trades?size=${size}`);
}

/**
 * Sum of every holding's unrealized P&L, added in whole cents so no float error
 * shows. Display only; each holding's figure comes from the backend.
 */
export function totalUnrealizedPnl(portfolio: Portfolio): string {
  const cents = portfolio.holdings.reduce(
    (sum, h) => sum + Math.round(Number(h.unrealizedPnl) * 100),
    0,
  );
  return (cents / 100).toFixed(2);
}
