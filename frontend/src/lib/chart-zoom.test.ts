import { describe, expect, it } from "vitest";
import { clampDomain, timeAtX, zoomAround } from "@/lib/chart-zoom";

const full = [0, 1000] as const;

describe("clampDomain", () => {
  it("keeps a domain inside the full range", () => {
    expect(clampDomain([-100, 200], full)).toEqual([0, 300]);
    expect(clampDomain([900, 1100], full)).toEqual([800, 1000]);
  });

  it("orders a drag made right to left", () => {
    expect(clampDomain([600, 400], full)).toEqual([400, 600]);
  });

  it("widens a tiny selection to the minimum span", () => {
    expect(clampDomain([500, 500], full)).toEqual([490, 510]);
  });

  it("returns null when the domain covers everything", () => {
    expect(clampDomain([-5, 2000], full)).toBeNull();
    expect(clampDomain([0, 1000], full)).toBeNull();
  });
});

describe("zoomAround", () => {
  it("zooms in around the pointer", () => {
    expect(zoomAround(null, full, 500, 0.5)).toEqual([250, 750]);
    expect(zoomAround(null, full, 0, 0.5)).toEqual([0, 500]);
  });

  it("zooms back out to the full range", () => {
    expect(zoomAround([250, 750], full, 500, 4)).toBeNull();
  });

  it("stops at the minimum span", () => {
    expect(zoomAround([495, 515], full, 505, 0.1)).toEqual([495, 515]);
  });
});

describe("timeAtX", () => {
  it("maps pixels across the plot to times", () => {
    expect(timeAtX(4, 4, 100, [0, 1000])).toBe(0);
    expect(timeAtX(54, 4, 100, [0, 1000])).toBe(500);
    expect(timeAtX(500, 4, 100, [0, 1000])).toBe(1000);
  });
});
