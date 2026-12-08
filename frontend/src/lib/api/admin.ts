"use client";

import { api } from "./client";
import type { components } from "./schema";
import { useApi } from "./use-api";

export type AuditPage = components["schemas"]["AuditPage"];
export type AuditEntry = components["schemas"]["AuditEntry"];
export type AuditEventType = components["schemas"]["AuditEventType"];
export type DemoStatus = components["schemas"]["DemoStatus"];
export type DemoResetResult = components["schemas"]["DemoResetResult"];

export const AUDIT_PAGE_SIZE = 25;

/** Audit rows, newest first, optionally of one event type (FR-12, TC021). Admin only. */
export function useAuditLog(type: AuditEventType | "", page: number) {
  const params = new URLSearchParams({
    page: String(page),
    size: String(AUDIT_PAGE_SIZE),
  });
  if (type) params.set("type", type);
  return useApi<AuditPage>(`/admin/audit?${params}`);
}

export function useDemoStatus() {
  return useApi<DemoStatus>("/admin/demo");
}

/** Rebuilds the demo account with fresh history (FR-12). Takes a few seconds. */
export function resetDemo() {
  return api.post<DemoResetResult>("/admin/demo/reset");
}
