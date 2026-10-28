import type { Metadata } from "next";
import { PagePlaceholder } from "@/components/page-placeholder";

export const metadata: Metadata = { title: "Portfolio · Horizon" };

export default function PortfolioPage() {
  return (
    <PagePlaceholder
      title="Portfolio"
      description="Your practice holdings, cash and trade history."
      comingSoon={[
        "Holdings and cash from the portfolio API (FR-04)",
        "Trade history and receipts (FR-08)",
      ]}
    />
  );
}
