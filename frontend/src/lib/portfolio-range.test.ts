import { describe, expect, it } from "vitest";
import { lastDays } from "@/lib/portfolio-range";

/** One point per day ending on 2026-12-08, oldest first. */
function days(count: number) {
  const end = Date.parse("2026-12-08T00:00:00Z");
  return Array.from({ length: count }, (_, i) => ({
    date: new Date(end - (count - 1 - i) * 86_400_000)
      .toISOString()
      .slice(0, 10),
    value: String(i),
  }));
}

describe("lastDays (G6)", () => {
  it("keeps the last 7, 30 or 90 days, ending today", () => {
    const points = days(90);
    expect(lastDays(points, 7)).toHaveLength(7);
    expect(lastDays(points, 7)[0].date).toBe("2026-12-02");
    expect(lastDays(points, 30)).toHaveLength(30);
    expect(lastDays(points, 90)).toHaveLength(90);
  });

  it("keeps everything when the history is shorter than the range", () => {
    expect(lastDays(days(12), 30)).toHaveLength(12);
  });

  it("counts calendar days across a month end", () => {
    const points = days(40);
    expect(lastDays(points, 30)[0].date).toBe("2026-11-09");
  });

  it("handles an empty history", () => {
    expect(lastDays([], 7)).toEqual([]);
  });
});
