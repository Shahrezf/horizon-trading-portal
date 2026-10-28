import type { Portfolio } from "@/lib/api/client";

/**
 * Mock GET /api/v1/portfolio response (FR-04) until the endpoint exists. Typed from
 * the OpenAPI schema so swapping in the real call is a one-line change. The numbers
 * add up: value = quantity x price, unrealizedPnl = value - quantity x averageCost,
 * totalValue = cashBalance + holdingsValue.
 *
 * The real watchlist is always empty in v1 (FR-09 is v2); it is filled here so the
 * card has something to show.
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
  watchlist: [
    {
      symbol: "ADA",
      name: "Cardano",
      price: "0.4512",
      change24hPercent: "2.1500",
    },
    {
      symbol: "XRP",
      name: "XRP",
      price: "0.5874",
      change24hPercent: "0.4200",
    },
    {
      symbol: "DOGE",
      name: "Dogecoin",
      price: "0.1623",
      change24hPercent: "-1.3200",
    },
    {
      symbol: "LINK",
      name: "Chainlink",
      price: "14.83",
      change24hPercent: "-0.8000",
    },
  ],
  freshness: {
    stale: false,
    source: "mock",
    asOf: "2026-10-28T14:00:00Z",
  },
};
