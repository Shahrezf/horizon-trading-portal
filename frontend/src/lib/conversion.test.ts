import { describe, expect, it } from "vitest";
import { estimateConversion } from "@/lib/conversion";

// The same cases as the backend's ConversionPricingTest, so the estimate matches the fill
describe("estimateConversion", () => {
  it("rounds proceeds down, the fee up and coins down", () => {
    expect(estimateConversion("COIN", "0.333", "123.45", "2500.00")).toEqual({
      ok: true,
      fromQuantity: "0.333",
      proceeds: "41.10",
      fee: "0.21",
      toQuantity: "0.016356",
    });
  });

  it("charges at least one cent", () => {
    expect(
      estimateConversion("COIN", "0.005", "100.00", "2500.00"),
    ).toMatchObject({ fee: "0.01", toQuantity: "0.000196" });
  });

  it("works from a dollar amount", () => {
    expect(estimateConversion("USD", "10.00", "3.00", "2500.00")).toMatchObject(
      {
        fromQuantity: "3.33333333",
        proceeds: "9.99",
        fee: "0.05",
      },
    );
  });

  it("matches the backend's example: 5 SOL to ETH", () => {
    expect(estimateConversion("COIN", "5", "100.00", "2500.00")).toMatchObject({
      proceeds: "500.00",
      fee: "2.50",
      toQuantity: "0.199",
    });
  });

  it("says when the fee would leave nothing", () => {
    expect(estimateConversion("COIN", "0.0001", "100.00", "2500.00")).toEqual({
      ok: false,
      reason: "too-small",
    });
  });

  it("waits for a usable input and prices", () => {
    expect(estimateConversion("USD", "", "1", "1")).toBeUndefined();
    expect(estimateConversion("USD", "abc", "1", "1")).toBeUndefined();
    expect(estimateConversion("USD", "5", undefined, "1")).toBeUndefined();
  });
});
