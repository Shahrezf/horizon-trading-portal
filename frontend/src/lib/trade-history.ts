import type { components } from "@/lib/api/schema";

type TradeSummary = components["schemas"]["TradeSummary"];

/** One row of a trade list: a plain buy or sell, or both legs of a conversion (F8). */
export type HistoryRow =
  | { kind: "trade"; trade: TradeSummary }
  | {
      kind: "conversion";
      conversionId: string;
      sell: TradeSummary | undefined;
      buy: TradeSummary | undefined;
    };

/**
 * Groups a conversion's SELL and BUY legs into one row, where the first of them appears.
 * A leg whose partner is on another page shows on its own as half a conversion.
 */
export function groupTrades(items: TradeSummary[]): HistoryRow[] {
  const rows: HistoryRow[] = [];
  const conversions = new Map<
    string,
    Extract<HistoryRow, { kind: "conversion" }>
  >();
  for (const t of items) {
    if (!t.conversionId) {
      rows.push({ kind: "trade", trade: t });
      continue;
    }
    let row = conversions.get(t.conversionId);
    if (!row) {
      row = {
        kind: "conversion",
        conversionId: t.conversionId,
        sell: undefined,
        buy: undefined,
      };
      conversions.set(t.conversionId, row);
      rows.push(row);
    }
    if (t.side === "SELL") row.sell = t;
    else row.buy = t;
  }
  return rows;
}
