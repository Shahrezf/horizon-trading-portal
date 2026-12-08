import { describe, expect, it } from "vitest";
import { freshnessState } from "@/lib/freshness";

describe("freshnessState", () => {
  it("is live for a fresh CoinGecko answer", () => {
    expect(freshnessState({ source: "live", stale: false })).toBe("live");
  });

  it("is cached when CoinGecko missed the last refresh but prices are recent", () => {
    expect(freshnessState({ source: "cache", stale: false })).toBe("cached");
  });

  it("is cached for the saved snapshot served after a restart", () => {
    expect(freshnessState({ source: "snapshot", stale: false })).toBe("cached");
  });

  it("is stale once prices are too old, whatever the source (TC026)", () => {
    expect(freshnessState({ source: "live", stale: true })).toBe("stale");
    expect(freshnessState({ source: "cache", stale: true })).toBe("stale");
  });

  it("is offline for generated sample prices, even when also stale (TC012)", () => {
    expect(freshnessState({ source: "mock", stale: true })).toBe("offline");
    expect(freshnessState({ source: "mock", stale: false })).toBe("offline");
  });
});
