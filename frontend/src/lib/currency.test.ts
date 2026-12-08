import { afterEach, describe, expect, it } from "vitest";
import {
  displayCurrency,
  enteredCurrency,
  multiply,
  setDisplay,
  toDisplay,
  toEntered,
  truncate,
} from "./currency";
import { formatAmount, formatMoney, formatPrice } from "./format";

afterEach(() => setDisplay({ currency: "USD", rate: undefined }));

describe("multiply", () => {
  it("multiplies decimal strings exactly", () => {
    expect(multiply("12.50", "1.385000")).toBe("17.31250000");
    expect(multiply("0.10", "0.20")).toBe("0.0200");
    expect(multiply("-573.87", "1.4")).toBe("-803.418");
    expect(multiply("100000000000.01", "1.385")).toBe("138500000000.01385");
  });

  it("falls back to a number for exponent notation", () => {
    expect(Number(multiply("1e-7", "2"))).toBeCloseTo(2e-7);
  });
});

describe("truncate", () => {
  it("cuts towards zero", () => {
    expect(truncate("17.3199", 2)).toBe("17.31");
    expect(truncate("-17.3199", 2)).toBe("-17.31");
    expect(truncate("5", 2)).toBe("5");
  });
});

describe("display currency", () => {
  it("stays in USD until a CAD rate is known", () => {
    setDisplay({ currency: "CAD", rate: undefined });
    expect(displayCurrency()).toBe("USD");
    expect(toDisplay("10.00")).toBe("10.00");
    expect(enteredCurrency()).toEqual({});
  });

  it("shows USD amounts in CAD", () => {
    setDisplay({ currency: "CAD", rate: "1.385000" });
    expect(toDisplay("10.00")).toBe("13.85000000");
    expect(formatMoney("10000.00")).toBe("CA$13,850.00");
    // A converted price keeps the USD price's precision
    expect(formatPrice("0.45120000")).toBe("CA$0.6249");
    expect(formatPrice("47654.12")).toBe("CA$66,000.96");
    expect(enteredCurrency()).toEqual({ currency: "CAD" });
  });

  it("rounds limits for typed amounts down", () => {
    setDisplay({ currency: "CAD", rate: "1.385000" });
    // 2238.51 x 1.385 = 3100.336...: never more CAD than the cash is worth
    expect(toEntered("2238.51", 2)).toBe("3100.33");
    expect(toEntered(undefined, 2)).toBeUndefined();
  });

  it("formats typed amounts without converting them again", () => {
    setDisplay({ currency: "CAD", rate: "1.385000" });
    expect(formatAmount("50")).toBe("CA$50.00");
    setDisplay({ currency: "USD", rate: "1.385000" });
    expect(formatAmount("50")).toBe("$50.00");
    expect(formatMoney("50")).toBe("$50.00");
  });
});
