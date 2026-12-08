import { describe, expect, it } from "vitest";
import {
  clampDomain,
  resolveZoom,
  timeAtX,
  toZoomState,
  zoomAround,
  zoomTowardsLatest,
} from "@/lib/chart-zoom";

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

describe("zoomTowardsLatest (G5)", () => {
  it("zooms in anchored at the end, so the newest point stays in view", () => {
    expect(zoomTowardsLatest(null, full, 0.5)).toEqual([500, 1000]);
    expect(zoomTowardsLatest([500, 1000], full, 0.5)).toEqual([750, 1000]);
  });

  it("keeps the right edge of a zoom that does not reach the end", () => {
    expect(zoomTowardsLatest([200, 600], full, 0.5)).toEqual([400, 600]);
  });

  it("zooms back out towards the start, then to the whole range", () => {
    expect(zoomTowardsLatest([750, 1000], full, 2)).toEqual([500, 1000]);
    expect(zoomTowardsLatest([500, 1000], full, 2)).toBeNull();
  });
});

describe("pinned zoom follows new points (G5)", () => {
  it("pins a zoom that ends at the newest point, not one that ends earlier", () => {
    expect(toZoomState([500, 1000], full)?.pinned).toBe(true);
    expect(toZoomState([200, 600], full)?.pinned).toBe(false);
    expect(toZoomState(null, full)).toBeNull();
  });

  it("moves a pinned zoom along when a new point arrives, keeping its width", () => {
    const state = toZoomState([500, 1000], full);
    expect(resolveZoom(state, [0, 1200])).toEqual([700, 1200]);
  });

  it("leaves an unpinned zoom where it was", () => {
    const state = toZoomState([200, 600], full);
    expect(resolveZoom(state, [0, 1200])).toEqual([200, 600]);
  });
});
