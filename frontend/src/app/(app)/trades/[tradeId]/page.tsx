import type { Metadata } from "next";
import { ReceiptView } from "./receipt-view";

export const metadata: Metadata = { title: "Trade receipt · Horizon" };

type Params = { params: Promise<{ tradeId: string }> };

export default async function TradeReceiptPage({ params }: Params) {
  const { tradeId } = await params;
  return <ReceiptView tradeId={tradeId} />;
}
