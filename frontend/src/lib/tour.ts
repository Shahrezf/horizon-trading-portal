// The guided tour on first sign-in (G10, NFR-07, TC030). It runs on the dashboard and points
// at the app shell, so it never navigates. Steps are plain data so they can be tested.
//
// driver.js puts titles and descriptions into the page as HTML, so they are fixed strings
// here: never interpolate user data (a display name, say) into them.

export type TourStep = {
  /**
   * `data-tour` values to point at, first visible one wins: the sidebar link on desktop,
   * the menu button on a phone. None means a centred card. A step whose targets are all
   * hidden is left out.
   */
  targets?: string[];
  title: string;
  description: string;
};

export const TOUR_STEPS: TourStep[] = [
  {
    title: "Welcome to Horizon",
    description:
      "A quick look around the app. You can skip at any time and restart the tour from Settings.",
  },
  {
    targets: ["practice"],
    title: "Practice mode",
    description:
      "Everything here uses simulated money at live prices. No real money moves, and nothing is financial advice.",
  },
  {
    targets: ["make-trade"],
    title: "Make a trade",
    description:
      "Pick a coin, then buy, sell or convert it on its page. Every order shows a review before it is placed.",
  },
  {
    targets: ["nav-markets", "mobile-nav"],
    title: "Markets",
    description:
      "Live prices for 30 coins, with charts you can zoom. Star a coin to add it to your watchlist.",
  },
  {
    targets: ["nav-portfolio", "mobile-nav"],
    title: "Portfolio",
    description:
      "Your holdings, profit and loss, and how your total value changed over time.",
  },
  {
    targets: ["summary"],
    title: "Your account at a glance",
    description:
      "Cash, coin value and the latest prices stay here on every page.",
  },
  {
    targets: ["account"],
    title: "Settings",
    description:
      "Change your theme, show amounts in Canadian dollars, or restart this tour.",
  },
];

/** The CSS selector for a `data-tour` value. */
export function tourSelector(target: string) {
  return `[data-tour="${target}"]`;
}

export type PlacedStep = Omit<TourStep, "targets"> & { element?: Element };

/**
 * The steps that can be shown now, each with the element it points at. `find` returns the
 * visible element for a `data-tour` value, or undefined when there is none on screen.
 */
export function placeSteps(
  steps: TourStep[],
  find: (target: string) => Element | undefined,
): PlacedStep[] {
  const placed: PlacedStep[] = [];
  for (const { targets, ...step } of steps) {
    if (!targets) {
      placed.push(step);
      continue;
    }
    const element = targets.map(find).find((e) => e !== undefined);
    if (element) placed.push({ ...step, element });
  }
  return placed;
}

/** The first element for a `data-tour` value that takes up space on the page. */
export function findVisible(target: string): Element | undefined {
  return Array.from(document.querySelectorAll(tourSelector(target))).find(
    (e) => e.getClientRects().length > 0,
  );
}

/** Settings sends users here to restart the tour. */
export const RESTART_TOUR_URL = "/dashboard?tour=1";
