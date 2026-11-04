import type { Metadata } from "next";
import { MarketsView } from "./markets-view";

export const metadata: Metadata = { title: "Markets · Horizon" };

export default function MarketsPage() {
  return <MarketsView />;
}
