import type { Metadata } from "next";
import { AssetView } from "./asset-view";

type Params = { params: Promise<{ symbol: string }> };

export async function generateMetadata({ params }: Params): Promise<Metadata> {
  const { symbol } = await params;
  return { title: `${symbol.toUpperCase()} · Markets · Horizon` };
}

export default async function AssetPage({ params }: Params) {
  const { symbol } = await params;
  return <AssetView symbol={symbol.toUpperCase()} />;
}
