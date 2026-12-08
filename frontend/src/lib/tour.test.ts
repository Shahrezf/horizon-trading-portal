import { describe, expect, it } from "vitest";
import { placeSteps, TOUR_STEPS, type TourStep } from "./tour";

const el = (name: string) => ({ name }) as unknown as Element;

describe("placeSteps", () => {
  const steps: TourStep[] = [
    { title: "Hello", description: "centred" },
    {
      targets: ["nav-markets", "mobile-nav"],
      title: "Markets",
      description: "",
    },
    { targets: ["summary"], title: "Summary", description: "" },
  ];

  it("uses the first visible target and keeps centred steps", () => {
    const desktop = { "nav-markets": el("sidebar"), summary: el("summary") };
    const placed = placeSteps(steps, (t) => desktop[t as keyof typeof desktop]);
    expect(placed.map((s) => s.title)).toEqual(["Hello", "Markets", "Summary"]);
    expect(placed[0].element).toBeUndefined();
    expect(placed[1].element).toBe(desktop["nav-markets"]);
  });

  it("falls back to another target and drops steps with nothing on screen", () => {
    // On a phone the sidebar is hidden: Markets points at the menu button, Summary goes
    const phone = { "mobile-nav": el("menu") };
    const placed = placeSteps(steps, (t) => phone[t as keyof typeof phone]);
    expect(placed.map((s) => s.title)).toEqual(["Hello", "Markets"]);
    expect(placed[1].element).toBe(phone["mobile-nav"]);
  });
});

describe("TOUR_STEPS", () => {
  it("starts with a welcome and keeps its text plain", () => {
    expect(TOUR_STEPS[0].targets).toBeUndefined();
    // driver.js renders these as HTML, so no markup or placeholders belong in them
    for (const step of TOUR_STEPS) {
      expect(`${step.title}${step.description}`).not.toMatch(/[<>{}]/);
    }
  });
});
