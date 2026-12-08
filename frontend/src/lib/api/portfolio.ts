"use client";

import type { components } from "./schema";
import { useApi } from "./use-api";

export type Portfolio = components["schemas"]["Portfolio"];
export type PortfolioPoint = components["schemas"]["PortfolioPoint"];
export type PortfolioHistory = components["schemas"]["PortfolioHistory"];
export type TradePage = components["schemas"]["TradePage"];
export type TradeSummary = components["schemas"]["TradeSummary"];

// Prices behind the valuation refresh every 2 minutes at most, cash on each trade
const PORTFOLIO_REFRESH_MS = 60_000;

/** Cash, holdings at current prices, and total value (FR-04). */
export function usePortfolio() {
  return useApi<Portfolio>("/portfolio", { refreshMs: PORTFOLIO_REFRESH_MS });
}

/** The browser's IANA time zone, or undefined when it cannot say (UTC days then). */
function browserTimeZone(): string | undefined {
  try {
    const tz = Intl.DateTimeFormat().resolvedOptions().timeZone;
    // Some misconfigured systems report "Etc/Unknown", which the backend refuses
    return tz && tz !== "Etc/Unknown" ? tz : undefined;
  } catch {
    return undefined;
  }
}

/**
 * Total value at the end of each of the last 30 days, oldest first. Days are the
 * user's own (their browser's time zone), so today's point is today's date (#102).
 */
export function usePortfolioHistory() {
  const tz = browserTimeZone();
  const path = tz
    ? `/portfolio/history?tz=${encodeURIComponent(tz)}`
    : "/portfolio/history";
  return useApi<PortfolioHistory>(path, { refreshMs: PORTFOLIO_REFRESH_MS });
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
