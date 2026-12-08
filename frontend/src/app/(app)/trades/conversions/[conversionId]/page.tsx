import type { Metadata } from "next";
import { ConversionReceiptView } from "./conversion-receipt-view";

export const metadata: Metadata = { title: "Conversion receipt · Horizon" };

type Params = { params: Promise<{ conversionId: string }> };

export default async function ConversionReceiptPage({ params }: Params) {
  const { conversionId } = await params;
  return <ConversionReceiptView conversionId={conversionId} />;
}
