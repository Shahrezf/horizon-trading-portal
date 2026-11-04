import type { Metadata } from "next";
import { DashboardView } from "./dashboard-view";

export const metadata: Metadata = { title: "Dashboard · Horizon" };

/**
 * Live market data from GET /market/* (FR-05) next to the portfolio, which stays
 * sample data until GET /portfolio exists (FR-04, T15). Sample cards are labelled.
 */
export default function DashboardPage() {
  return <DashboardView />;
}
