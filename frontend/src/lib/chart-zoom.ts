/**
 * Zoom maths for the price chart (F7). A domain is [start, end] in milliseconds on the
 * time axis. Display only: prices are never computed from these numbers.
 */
export type Domain = readonly [number, number];

/** Never zoom in closer than this share of the full range, so a few points stay visible. */
export const MIN_SPAN_SHARE = 0.02;

/** Keep `domain` inside `full` and at least the minimum span wide. Null means "not zoomed". */
export function clampDomain(domain: Domain, full: Domain): Domain | null {
  const fullSpan = full[1] - full[0];
  if (fullSpan <= 0) return null;
  let [start, end] = domain[0] <= domain[1] ? domain : [domain[1], domain[0]];
  const minSpan = fullSpan * MIN_SPAN_SHARE;
  if (end - start < minSpan) {
    const mid = (start + end) / 2;
    start = mid - minSpan / 2;
    end = mid + minSpan / 2;
  }
  const span = Math.min(end - start, fullSpan);
  if (start < full[0]) start = full[0];
  if (start + span > full[1]) start = full[1] - span;
  end = start + span;
  if (start <= full[0] && end >= full[1]) return null;
  return [start, end];
}

/**
 * Zoom by `factor` (below 1 zooms in, above 1 zooms out), keeping the time under the
 * pointer (`center`) at the same place on screen.
 */
export function zoomAround(
  current: Domain | null,
  full: Domain,
  center: number,
  factor: number,
): Domain | null {
  const [start, end] = current ?? full;
  const c = Math.min(Math.max(center, start), end);
  return clampDomain([c - (c - start) * factor, c + (end - c) * factor], full);
}

/** The time at a horizontal pixel position, given the plot area's left edge and width. */
export function timeAtX(
  x: number,
  plotLeft: number,
  plotWidth: number,
  domain: Domain,
): number {
  const share = plotWidth > 0 ? (x - plotLeft) / plotWidth : 0;
  const clamped = Math.min(Math.max(share, 0), 1);
  return domain[0] + clamped * (domain[1] - domain[0]);
}
