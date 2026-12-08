// Ranges for the Portfolio performance chart (G6): daily points only, no 1D or Live.
// The backend sends up to 90 days; the chart shows the last 7, 30 or 90 of them.

export const PORTFOLIO_RANGES = [7, 30, 90] as const;
export type PortfolioRange = (typeof PORTFOLIO_RANGES)[number];

/**
 * The points within the last `days` days, counted back from the newest point (today).
 * Points are one per day, oldest first, with `date` as YYYY-MM-DD.
 */
export function lastDays<T extends { date: string }>(
  points: T[],
  days: number,
): T[] {
  if (points.length === 0) return points;
  const newest = Date.parse(`${points[points.length - 1].date}T00:00:00Z`);
  const from = newest - (days - 1) * 86_400_000;
  return points.filter((p) => Date.parse(`${p.date}T00:00:00Z`) >= from);
}
