"use client";

import { useEffect, useRef, useState } from "react";
import { RotateCcwIcon, ZoomInIcon, ZoomOutIcon } from "lucide-react";
import { Button } from "@/components/ui/button";
import {
  clampDomain,
  resolveZoom,
  timeAtX,
  toZoomState,
  zoomAround,
  zoomTowardsLatest,
  type Domain,
  type ZoomState,
} from "@/lib/chart-zoom";

/** A drag shorter than this many pixels is a click, not a zoom. */
const MIN_DRAG_PX = 6;
const BUTTON_ZOOM = 0.5;

/**
 * Zoom for a time-axis chart (F7, G5): drag across it, pinch or Ctrl+scroll around the
 * pointer, double-click to reset, and the + and - buttons zoom towards the newest point.
 * A zoom that reaches the newest point moves along as new points arrive.
 *
 * `plot` says where the plot area sits inside the wrapper: its left offset and how much
 * of the width is not plot (margins plus the price axis).
 */
export function useChartZoom(
  full: Domain,
  plot: { left: number; nonPlotWidth: number },
) {
  const wrapperRef = useRef<HTMLDivElement>(null);
  const [state, setState] = useState<ZoomState | null>(null);
  const [drag, setDrag] = useState<{ from: number; to: number } | null>(null);
  const dragStartX = useRef(0);

  const zoom = resolveZoom(state, full);
  const domain: Domain = zoom ?? full;
  const setZoom = (d: Domain | null) => setState(toZoomState(d, full));

  // Latest values for the wheel listener, which is attached once
  const view = useRef({ zoom, full, domain, plot });
  useEffect(() => {
    view.current = { zoom, full, domain, plot };
  });

  const timeAt = (clientX: number) => {
    const rect = wrapperRef.current?.getBoundingClientRect();
    if (!rect) return domain[0];
    return timeAtX(
      clientX - rect.left,
      plot.left,
      rect.width - plot.nonPlotWidth,
      domain,
    );
  };

  useEffect(() => {
    const el = wrapperRef.current;
    if (!el) return;
    // Pinch on a trackpad arrives as a wheel event with ctrlKey set. Plain scrolling is
    // left alone so the page still scrolls past the chart.
    const onWheel = (e: WheelEvent) => {
      if (!e.ctrlKey && !e.metaKey) return;
      e.preventDefault();
      const rect = el.getBoundingClientRect();
      const { zoom: z, full: f, domain: d, plot: p } = view.current;
      const center = timeAtX(
        e.clientX - rect.left,
        p.left,
        rect.width - p.nonPlotWidth,
        d,
      );
      const factor = Math.min(Math.max(Math.exp(e.deltaY * 0.01), 0.5), 2);
      setState(toZoomState(zoomAround(z, f, center, factor), f));
    };
    el.addEventListener("wheel", onWheel, { passive: false });
    return () => el.removeEventListener("wheel", onWheel);
  }, []);

  const wrapperProps = {
    ref: wrapperRef,
    className: "cursor-crosshair touch-pan-y select-none",
    onPointerDown: (e: React.PointerEvent) => {
      if (e.button !== 0 || e.pointerType === "touch") return;
      dragStartX.current = e.clientX;
      const t = timeAt(e.clientX);
      setDrag({ from: t, to: t });
    },
    onPointerMove: (e: React.PointerEvent) => {
      if (drag) setDrag({ ...drag, to: timeAt(e.clientX) });
    },
    onPointerUp: (e: React.PointerEvent) => {
      if (!drag) return;
      if (Math.abs(e.clientX - dragStartX.current) >= MIN_DRAG_PX) {
        setZoom(clampDomain([drag.from, timeAt(e.clientX)], full));
      }
      setDrag(null);
    },
    onPointerLeave: () => setDrag(null),
    onDoubleClick: () => setZoom(null),
  };

  return {
    wrapperProps,
    zoom,
    domain,
    drag,
    zoomIn: () => setZoom(zoomTowardsLatest(zoom, full, BUTTON_ZOOM)),
    zoomOut: () => setZoom(zoomTowardsLatest(zoom, full, 1 / BUTTON_ZOOM)),
    reset: () => setZoom(null),
  };
}

/** The hint and the zoom buttons under a zoomable chart. */
export function ZoomControls({
  zoomed,
  onZoomIn,
  onZoomOut,
  onReset,
}: {
  zoomed: boolean;
  onZoomIn: () => void;
  onZoomOut: () => void;
  onReset: () => void;
}) {
  return (
    <div className="flex items-center justify-between gap-2 text-xs text-muted-foreground">
      <span className="hidden sm:inline">
        Drag to zoom · pinch or Ctrl+scroll · double-click to reset
      </span>
      <div className="ml-auto flex items-center gap-1">
        <Button
          type="button"
          variant="ghost"
          size="icon-xs"
          aria-label="Zoom in towards the latest"
          onClick={onZoomIn}
        >
          <ZoomInIcon aria-hidden />
        </Button>
        <Button
          type="button"
          variant="ghost"
          size="icon-xs"
          aria-label="Zoom out"
          disabled={!zoomed}
          onClick={onZoomOut}
        >
          <ZoomOutIcon aria-hidden />
        </Button>
        <Button
          type="button"
          variant="ghost"
          size="xs"
          disabled={!zoomed}
          onClick={onReset}
        >
          <RotateCcwIcon aria-hidden />
          Reset zoom
        </Button>
      </div>
    </div>
  );
}

/** Points inside the zoom, plus one on each side so the line runs to the edges. */
export function withinPlusEdges<T extends { time: number }>(
  data: T[],
  [start, end]: Domain,
): T[] {
  let from = data.findIndex((p) => p.time >= start);
  if (from === -1) from = data.length - 1;
  let to = data.length - 1;
  while (to > 0 && data[to].time > end) to--;
  return data.slice(Math.max(from - 1, 0), Math.min(to + 2, data.length));
}
