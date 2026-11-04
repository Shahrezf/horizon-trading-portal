import type { Metadata } from "next";
import { PagePlaceholder } from "@/components/page-placeholder";

export const metadata: Metadata = { title: "Markets · Horizon" };

export default function MarketsPage() {
  return (
    <PagePlaceholder
      title="Markets"
      description="Browse crypto prices and open an asset to trade."
      comingSoon={[
        "Live prices from CoinGecko with a stale-data badge (FR-05, NFR-05)",
        "Asset detail with price chart (FR-05)",
        "Buy and sell with order review (FR-06, FR-07)",
      ]}
    />
  );
}
