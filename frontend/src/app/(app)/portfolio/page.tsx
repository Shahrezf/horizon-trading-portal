import type { Metadata } from "next";
import { PortfolioView } from "./portfolio-view";

export const metadata: Metadata = { title: "Portfolio · Horizon" };

/** The user's practice holdings, cash, value history and recent trades (FR-04, FR-08). */
export default function PortfolioPage() {
  return <PortfolioView />;
}
