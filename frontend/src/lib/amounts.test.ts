import { describe, expect, it } from "vitest";
import {
  addQuickAmount,
  amountAtPercent,
  coinsToUsd,
  fromUnits,
  percentForAmount,
  percentOf,
  sliderEnabled,
  toUnits,
  usdToCoins,
  type Limits,
} from "./amounts";

const buy: Limits = {
  side: "BUY",
  cash: "2238.50",
  held: "0.00548218",
  price: "47183.00000000",
};
const sell: Limits = { ...buy, side: "SELL" };

describe("toUnits and fromUnits", () => {
  it("reads decimal strings exactly", () => {
    expect(toUnits("12.34", 2)).toBe(BigInt(1234));
    expect(toUnits("0.00548218", 8)).toBe(BigInt(548218));
    expect(toUnits("5", 2)).toBe(BigInt(500));
    expect(toUnits(".5", 2)).toBe(BigInt(50));
    expect(toUnits("7.", 2)).toBe(BigInt(700));
  });

  it("cuts extra places instead of rounding up", () => {
    expect(toUnits("1.999", 2)).toBe(BigInt(199));
  });

  it("refuses anything that is not a plain decimal", () => {
    for (const bad of ["", " ", ".", "-1", "1e3", "abc", "1.2.3", "$5"]) {
      expect(toUnits(bad, 2)).toBeUndefined();
    }
  });

  it("writes dollars with 2 places and coins without trailing zeros", () => {
    expect(fromUnits(BigInt(1234), 2)).toBe("12.34");
    expect(fromUnits(BigInt(500), 2)).toBe("5.00");
    expect(fromUnits(BigInt(540000), 8)).toBe("0.0054");
    expect(fromUnits(BigInt(100000000), 8)).toBe("1");
  });

  it("avoids the float error that 0.1 + 0.2 has", () => {
    const sum =
      (toUnits("0.1", 2) ?? BigInt(0)) + (toUnits("0.2", 2) ?? BigInt(0));
    expect(fromUnits(sum, 2)).toBe("0.30");
  });
});

describe("price conversion", () => {
  const price = toUnits("47183", 8) ?? BigInt(0);

  it("rounds coins down to 8 places", () => {
    // $100 / 47183 = 0.0021194074...
    expect(fromUnits(usdToCoins(BigInt(10000), price), 8)).toBe("0.0021194");
  });

  it("rounds dollars down to the cent", () => {
    // 0.00548218 x 47183 = 258.66570...
    expect(fromUnits(coinsToUsd(BigInt(548218), price), 2)).toBe("258.66");
  });

  it("gives nothing at a zero price", () => {
    expect(usdToCoins(BigInt(10000), BigInt(0))).toBe(BigInt(0));
  });
});

describe("percentOf", () => {
  it("rounds down and gives the exact maximum at 100", () => {
    expect(percentOf(BigInt(223850), 50)).toBe(BigInt(111925));
    expect(percentOf(BigInt(548218), 33)).toBe(BigInt(180911));
    expect(percentOf(BigInt(548218), 100)).toBe(BigInt(548218));
  });

  it("clamps to 0..100", () => {
    expect(percentOf(BigInt(100), -5)).toBe(BigInt(0));
    expect(percentOf(BigInt(100), 150)).toBe(BigInt(100));
  });
});

describe("slider", () => {
  it("ranges over cash on a buy, in dollars", () => {
    expect(amountAtPercent(buy, 50)).toBe("1119.25");
    expect(amountAtPercent(buy, 100)).toBe("2238.50");
  });

  it("ranges over coins held on a sell, and 100 percent is the exact holding", () => {
    expect(amountAtPercent(sell, 25)).toBe("0.00137054");
    expect(amountAtPercent(sell, 100)).toBe("0.00548218");
  });

  it("leaves the box empty at 0", () => {
    expect(amountAtPercent(buy, 0)).toBe("");
  });

  it("is off with no cash or no coins", () => {
    expect(sliderEnabled({ ...buy, cash: "0.00" })).toBe(false);
    expect(sliderEnabled({ ...sell, held: undefined })).toBe(false);
    expect(sliderEnabled(buy)).toBe(true);
  });

  it("follows what is typed, in either unit", () => {
    expect(percentForAmount(buy, "USD", "1119.25")).toBe(50);
    expect(percentForAmount(buy, "USD", "9999")).toBe(100);
    expect(percentForAmount(buy, "USD", "")).toBe(0);
    expect(percentForAmount(buy, "USD", "abc")).toBe(0);
    expect(percentForAmount(sell, "COIN", "0.00274109")).toBe(50);
    // $129.33 of BTC is about half the holding
    expect(percentForAmount(sell, "USD", "129.33")).toBeCloseTo(50, 0);
    // 0.0237 BTC x 47183 = $1,118.24, about half the cash
    expect(percentForAmount(buy, "COIN", "0.0237")).toBeCloseTo(50, 0);
  });
});

describe("quick amounts", () => {
  it("adds dollars on a buy", () => {
    expect(addQuickAmount(buy, "USD", "", "5")).toEqual({
      unit: "USD",
      value: "5.00",
    });
    expect(addQuickAmount(buy, "USD", "12.5", "100")).toEqual({
      unit: "USD",
      value: "112.50",
    });
  });

  it("is disabled on a buy that would pass the cash", () => {
    expect(addQuickAmount(buy, "USD", "", "1000")).toBeDefined();
    expect(addQuickAmount(buy, "USD", "1300", "1000")).toBeUndefined();
    expect(addQuickAmount(buy, "USD", "2238.50", "5")).toBeUndefined();
  });

  it("adds coins worth the dollars in coin mode", () => {
    expect(addQuickAmount(buy, "COIN", "", "100")).toEqual({
      unit: "COIN",
      value: "0.0021194",
    });
  });

  it("adds dollars on a sell, capped at the holding as an exact quantity", () => {
    expect(addQuickAmount(sell, "USD", "", "50")).toEqual({
      unit: "USD",
      value: "50.00",
    });
    // The holding is worth $258.66, so +$1,000 sells all of it, with no dust
    expect(addQuickAmount(sell, "USD", "", "1000")).toEqual({
      unit: "COIN",
      value: "0.00548218",
    });
    expect(addQuickAmount(sell, "COIN", "0.005", "100")).toEqual({
      unit: "COIN",
      value: "0.00548218",
    });
    expect(addQuickAmount(sell, "COIN", "0.00548218", "5")).toBeUndefined();
  });

  it("does nothing without a holding or a price", () => {
    expect(
      addQuickAmount({ ...sell, held: undefined }, "USD", "", "5"),
    ).toBeUndefined();
    expect(
      addQuickAmount({ ...buy, price: undefined }, "USD", "", "5"),
    ).toBeUndefined();
  });

  it("starts over when the box holds something unreadable", () => {
    expect(addQuickAmount(buy, "USD", "abc", "10")).toEqual({
      unit: "USD",
      value: "10.00",
    });
  });
});
