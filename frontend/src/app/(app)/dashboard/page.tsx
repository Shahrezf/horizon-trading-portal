import type { Metadata } from "next";
import { DashboardView } from "./dashboard-view";

export const metadata: Metadata = { title: "Dashboard · Horizon" };

/**
 * Live market data from GET /market/* (FR-05) next to the user's portfolio from
 * GET /portfolio (FR-04): wallet cash plus coins at current prices.
 */
export default function DashboardPage() {
  return <DashboardView />;
}
