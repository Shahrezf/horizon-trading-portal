import { describe, expect, it } from "vitest";
import { ema, rsi, sma } from "./indicators";

const closes = (values: number[]) =>
  values.map((close, i) => ({ time: i, close }));

describe("indicators", () => {
  it("sma averages the last n closes", () => {
    expect(sma(closes([1, 2, 3, 4]), 2)).toEqual([
      { time: 1, value: 1.5 },
      { time: 2, value: 2.5 },
      { time: 3, value: 3.5 },
    ]);
  });

  it("ema starts at the sma and weights recent closes", () => {
    const out = ema(closes([1, 2, 3, 10]), 3);
    expect(out[0]).toEqual({ time: 2, value: 2 });
    expect(out[1].value).toBeCloseTo(6); // 10 * 0.5 + 2 * 0.5
  });

  it("rsi is 100 when prices only rise and 0 when they only fall", () => {
    expect(rsi(closes([1, 2, 3, 4, 5]), 3).every((p) => p.value === 100)).toBe(
      true,
    );
    expect(rsi(closes([5, 4, 3, 2, 1]), 3).every((p) => p.value === 0)).toBe(
      true,
    );
  });

  it("returns nothing without enough closes", () => {
    expect(sma(closes([1]), 2)).toEqual([]);
    expect(ema(closes([1]), 2)).toEqual([]);
    expect(rsi(closes([1, 2]), 2)).toEqual([]);
  });
});
