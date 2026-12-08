import { describe, expect, it } from "vitest";
import { groupTrades } from "@/lib/trade-history";

const trade = (
  id: string,
  side: "BUY" | "SELL",
  conversionId: string | null = null,
) => ({
  id,
  symbol: side === "BUY" ? "ETH" : "SOL",
  side,
  quantity: "1.00000000",
  price: "100.00",
  total: "100.00",
  fee: "0.00",
  conversionId,
  executedAt: "2026-12-07T12:00:00Z",
});

describe("groupTrades", () => {
  it("keeps plain trades as they are", () => {
    const rows = groupTrades([trade("a", "BUY"), trade("b", "SELL")]);
    expect(rows.map((r) => r.kind)).toEqual(["trade", "trade"]);
  });

  it("puts both legs of a conversion in one row where the first appears", () => {
    const rows = groupTrades([
      trade("a", "BUY"),
      trade("buy", "BUY", "c1"),
      trade("sell", "SELL", "c1"),
      trade("b", "SELL"),
    ]);
    expect(rows).toHaveLength(3);
    expect(rows[1]).toMatchObject({
      kind: "conversion",
      conversionId: "c1",
      sell: { id: "sell" },
      buy: { id: "buy" },
    });
  });

  it("shows a leg whose partner is on another page", () => {
    const rows = groupTrades([trade("buy", "BUY", "c1")]);
    expect(rows[0]).toMatchObject({ kind: "conversion", sell: undefined });
  });
});
