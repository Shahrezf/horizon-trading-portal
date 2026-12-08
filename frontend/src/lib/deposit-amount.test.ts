import { describe, expect, it } from "vitest";
import { validateDepositAmount } from "./deposit-amount";

describe("validateDepositAmount (FR-03, TC009)", () => {
  it("accepts whole and two-decimal amounts up to the limit", () => {
    expect(validateDepositAmount("10000")).toBeUndefined();
    expect(validateDepositAmount(" 1234.56 ")).toBeUndefined();
    expect(validateDepositAmount("1000000")).toBeUndefined();
  });

  it("asks for an amount when the box is empty", () => {
    expect(validateDepositAmount("  ")).toBe("Enter an amount.");
  });

  it("says a negative amount must be above zero (#126)", () => {
    expect(validateDepositAmount("-500")).toBe(
      "Enter an amount greater than $0.00.",
    );
    expect(validateDepositAmount("-0.5")).toBe(
      "Enter an amount greater than $0.00.",
    );
  });

  it("refuses zero", () => {
    expect(validateDepositAmount("0")).toBe(
      "Enter an amount greater than $0.00.",
    );
    expect(validateDepositAmount("0.00")).toBe(
      "Enter an amount greater than $0.00.",
    );
  });

  it("refuses more than two decimals or text", () => {
    expect(validateDepositAmount("10.123")).toBe(
      "Use a number with at most 2 decimal places.",
    );
    expect(validateDepositAmount("abc")).toBe(
      "Use a number with at most 2 decimal places.",
    );
  });

  it("refuses more than the deposit limit", () => {
    expect(validateDepositAmount("1000000.01")).toBe(
      "The most you can add at once is $1,000,000.00.",
    );
  });
});
