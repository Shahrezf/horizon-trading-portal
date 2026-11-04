import type { Portfolio } from "@/lib/api/client";

/**
 * Mock GET /api/v1/portfolio response (FR-04) until the endpoint exists (T13/T15,
 * positions from the Alpaca sandbox). Typed from the OpenAPI schema so swapping in
 * the real call is a one-line change. The numbers add up: value = quantity x price,
 * unrealizedPnl = value - quantity x averageCost, totalValue = cashBalance +
 * holdingsValue. Every card that shows it carries the "Sample data" badge.
 *
 * The watchlist is always empty in v1 (FR-09 is v2).
 */
export const SAMPLE_PORTFOLIO: Portfolio = {
  cashBalance: "6498.22",
  holdingsValue: "23501.78",
  totalValue: "30000.00",
  holdings: [
    {
      symbol: "BTC",
      name: "Bitcoin",
      quantity: "0.15000000",
      price: "65012.34",
      value: "9751.85",
      averageCost: "61200.00",
      unrealizedPnl: "571.85",
    },
    {
      symbol: "ETH",
      name: "Ethereum",
      quantity: "2.50000000",
      price: "3120.45",
      value: "7801.13",
      averageCost: "3350.00",
      unrealizedPnl: "-573.87",
    },
    {
      symbol: "SOL",
      name: "Solana",
      quantity: "40.00000000",
      price: "148.72",
      value: "5948.80",
      averageCost: "132.50",
      unrealizedPnl: "648.80",
    },
  ],
  watchlist: [],
  freshness: {
    stale: false,
    source: "mock",
    asOf: "2026-10-28T14:00:00Z",
  },
};

export type SamplePoint = { date: string; value: string };

/**
 * 30 days of sample portfolio value ending at SAMPLE_PORTFOLIO.totalValue, for the
 * performance chart. Deterministic, in whole cents, so it never changes between
 * reloads.
 */
export const SAMPLE_HISTORY: SamplePoint[] = (() => {
  const days = 30;
  let seed = 11;
  const random = () => (seed = (seed * 16807) % 2147483647) / 2147483647;
  const cents: number[] = [3_000_000];
  for (let i = 1; i < days; i++) {
    // Walk backwards from today; a slight upward drift reads as "practising well"
    const stepBp = Math.round((random() - 0.56) * 260);
    cents.push(Math.round((cents[i - 1] * (10_000 + stepBp)) / 10_000));
  }
  cents.reverse();
  const end = Date.UTC(2026, 10, 3);
  return cents.map((c, i) => ({
    date: new Date(end - (days - 1 - i) * 86_400_000)
      .toISOString()
      .slice(0, 10),
    value: (c / 100).toFixed(2),
  }));
})();
