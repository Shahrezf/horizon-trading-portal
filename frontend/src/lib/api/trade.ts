"use client";

import { api } from "./client";
import type { components } from "./schema";
import { useApi } from "./use-api";

export type Side = components["schemas"]["Side"];
export type TradeRequest = components["schemas"]["TradeRequest"];
export type TradePreview = components["schemas"]["TradePreview"];
export type TradeReceipt = components["schemas"]["TradeReceipt"];

/** Order review (FR-07, TC013): what the order would do at the server price. Saves nothing. */
export function previewTrade(order: TradeRequest) {
  return api.post<TradePreview>("/trades/preview", order);
}

/**
 * Executes an order (FR-06, FR-08). `key` is made once when the review opens and reused
 * for every retry and double-click, so the backend fills it at most once (TC025).
 */
export function executeTrade(order: TradeRequest, key: string) {
  return api.post<TradeReceipt>("/trades", order, { "Idempotency-Key": key });
}

export function useTrade(tradeId: string) {
  return useApi<TradeReceipt>(`/trades/${encodeURIComponent(tradeId)}`);
}
