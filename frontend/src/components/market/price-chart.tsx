"use client";

import { useEffect, useId, useRef, useState } from "react";
import {
  Area,
  AreaChart,
  CartesianGrid,
  ReferenceArea,
  ReferenceLine,
  XAxis,
  YAxis,
} from "recharts";
import { RotateCcwIcon, ZoomInIcon, ZoomOutIcon } from "lucide-react";
import { Button } from "@/components/ui/button";
import {
  ChartContainer,
  ChartTooltip,
  type ChartConfig,
} from "@/components/ui/chart";
import { Skeleton } from "@/components/ui/skeleton";
import { toChartNumber, type Candle, type PricePoint } from "@/lib/api/market";
import {
  clampDomain,
  timeAtX,
  zoomAround,
  type Domain,
} from "@/lib/chart-zoom";
import { formatPrice } from "@/lib/format";
import { cn } from "@/lib/utils";

type Point = { time: number; price: number; priceText: string };

const dayFormat = new Intl.DateTimeFormat("en-US", {
  month: "short",
  day: "numeric",
});
const hourFormat = new Intl.DateTimeFormat("en-US", {
  hour: "numeric",
  minute: "2-digit",
});
const fullFormat = new Intl.DateTimeFormat("en-US", {
  month: "short",
  day: "numeric",
  hour: "numeric",
  minute: "2-digit",
});

const MARGIN = { top: 8, right: 4, bottom: 0, left: 4 };
const Y_AXIS_WIDTH = 72;
const TWO_DAYS_MS = 2 * 24 * 60 * 60 * 1000;
/** A drag shorter than this many pixels is a click, not a zoom. */
const MIN_DRAG_PX = 6;
const BUTTON_ZOOM = 0.5;

/** Change over the visible range, for the chart header. Display only. */
export function rangeChange(candles: Candle[]): string | null {
  if (candles.length < 2) return null;
  return percentChange(candles[0].open, candles[candles.length - 1].close);
}

/** Change from the first point to the last, for the Live header. Display only. */
export function pointsChange(points: PricePoint[]): string | null {
  if (points.length < 2) return null;
  return percentChange(points[0].price, points[points.length - 1].price);
}

function percentChange(from: string, to: string): string | null {
  const first = toChartNumber(from);
  const last = toChartNumber(to);
  if (!first) return null;
  return (((last - first) / first) * 100).toFixed(4);
}

/**
 * Prices as a gradient area chart, coloured by the direction of the range. Drag across
 * it to zoom in, pinch or Ctrl+scroll to zoom around the pointer, double-click or
 * "Reset" to see the whole range again (F7). With `live`, the newest price gets a
 * pulsing dot and a label on the price axis.
 */
export function PriceChart({
  points,
  loading,
  live,
  className,
}: {
  points: PricePoint[] | undefined;
  loading?: boolean;
  live?: boolean;
  className?: string;
}) {
  if (loading || !points) {
    return <Skeleton className={cn("h-64 w-full rounded-lg", className)} />;
  }
  if (points.length < 2) {
    return (
      <div
        className={cn(
          "flex h-64 items-center justify-center rounded-lg border border-dashed text-sm text-muted-foreground",
          className,
        )}
      >
        No chart data for this range yet.
      </div>
    );
  }
  return <ZoomableChart points={points} live={live} className={className} />;
}

function ZoomableChart({
  points,
  live,
  className,
}: {
  points: PricePoint[];
  live?: boolean;
  className?: string;
}) {
  const gradientId = useId().replace(/:/g, "");
  const wrapperRef = useRef<HTMLDivElement>(null);
  const [zoom, setZoom] = useState<Domain | null>(null);
  const [drag, setDrag] = useState<{ from: number; to: number } | null>(null);
  const dragStartX = useRef(0);

  const data: Point[] = points.map((p) => ({
    time: p.time * 1000,
    price: toChartNumber(p.price),
    priceText: p.price,
  }));
  const full: Domain = [data[0].time, data[data.length - 1].time];
  const domain: Domain = zoom ?? full;
  const visible = zoom ? withinPlusEdges(data, zoom) : data;

  // Latest values for the wheel listener, which is attached once
  const view = useRef({ zoom, full, domain });
  useEffect(() => {
    view.current = { zoom, full, domain };
  });

  const timeAt = (clientX: number) => {
    const rect = wrapperRef.current?.getBoundingClientRect();
    if (!rect) return domain[0];
    const plotWidth = rect.width - MARGIN.left - MARGIN.right - Y_AXIS_WIDTH;
    return timeAtX(clientX - rect.left, MARGIN.left, plotWidth, domain);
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
      const { zoom: z, full: f, domain: d } = view.current;
      const plotWidth = rect.width - MARGIN.left - MARGIN.right - Y_AXIS_WIDTH;
      const center = timeAtX(e.clientX - rect.left, MARGIN.left, plotWidth, d);
      const factor = Math.min(Math.max(Math.exp(e.deltaY * 0.01), 0.5), 2);
      setZoom(zoomAround(z, f, center, factor));
    };
    el.addEventListener("wheel", onWheel, { passive: false });
    return () => el.removeEventListener("wheel", onWheel);
  }, []);

  const first = visible[0];
  const last = visible[visible.length - 1];
  // Coloured by the whole range, so it matches the header change while zoomed
  const down = data[data.length - 1].price < data[0].price;
  const config = {
    price: { label: "Price", color: down ? "var(--loss)" : "var(--chart-1)" },
  } satisfies ChartConfig;
  const latest = data[data.length - 1];
  const showsLatest = !zoom || zoom[1] >= latest.time;
  const hourTicks = domain[1] - domain[0] < TWO_DAYS_MS;

  return (
    <div className="flex flex-col gap-2">
      <div
        ref={wrapperRef}
        className="cursor-crosshair touch-pan-y select-none"
        onPointerDown={(e) => {
          if (e.button !== 0 || e.pointerType === "touch") return;
          dragStartX.current = e.clientX;
          const t = timeAt(e.clientX);
          setDrag({ from: t, to: t });
        }}
        onPointerMove={(e) => {
          if (drag) setDrag({ ...drag, to: timeAt(e.clientX) });
        }}
        onPointerUp={(e) => {
          if (!drag) return;
          if (Math.abs(e.clientX - dragStartX.current) >= MIN_DRAG_PX) {
            setZoom(clampDomain([drag.from, timeAt(e.clientX)], full));
          }
          setDrag(null);
        }}
        onPointerLeave={() => setDrag(null)}
        onDoubleClick={() => setZoom(null)}
      >
        <ChartContainer
          config={config}
          className={cn("aspect-auto h-64 w-full", className)}
          initialDimension={{ width: 640, height: 256 }}
          role="img"
          aria-label={`Price chart${zoom ? ", zoomed in" : ""}, from ${formatPrice(first.priceText)} to ${formatPrice(last.priceText)}`}
        >
          <AreaChart data={visible} margin={MARGIN}>
            <defs>
              <linearGradient id={gradientId} x1="0" y1="0" x2="0" y2="1">
                <stop
                  offset="0%"
                  stopColor="var(--color-price)"
                  stopOpacity={0.28}
                />
                <stop
                  offset="100%"
                  stopColor="var(--color-price)"
                  stopOpacity={0}
                />
              </linearGradient>
            </defs>
            <CartesianGrid vertical={false} strokeDasharray="4 4" />
            <XAxis
              dataKey="time"
              type="number"
              scale="time"
              domain={[domain[0], domain[1]]}
              allowDataOverflow
              tickLine={false}
              axisLine={false}
              tickMargin={8}
              minTickGap={48}
              tickFormatter={(t: number) =>
                hourTicks ? hourFormat.format(t) : dayFormat.format(t)
              }
            />
            <YAxis
              orientation="right"
              domain={["auto", "auto"]}
              tickLine={false}
              axisLine={false}
              width={Y_AXIS_WIDTH}
              tickFormatter={(v: number) => compact(v)}
            />
            {!drag && (
              <ChartTooltip
                cursor={{ strokeDasharray: "3 3" }}
                content={({ active, payload }) => {
                  const p = payload?.[0]?.payload as Point | undefined;
                  if (!active || !p) return null;
                  return (
                    <div className="rounded-lg bg-foreground px-2.5 py-1.5 text-xs text-background shadow-lg">
                      <div className="opacity-70">
                        {fullFormat.format(p.time)}
                      </div>
                      <div className="figure text-sm font-semibold">
                        {formatPrice(p.priceText)}
                      </div>
                    </div>
                  );
                }}
              />
            )}
            {live && showsLatest && (
              <ReferenceLine
                y={latest.price}
                stroke="var(--color-price)"
                strokeDasharray="2 3"
                strokeOpacity={0.6}
                label={(props: { viewBox?: LineBox }) => (
                  <LivePriceLabel
                    viewBox={props.viewBox}
                    text={formatPrice(latest.priceText)}
                  />
                )}
              />
            )}
            <Area
              dataKey="price"
              type="monotone"
              stroke="var(--color-price)"
              strokeWidth={2}
              fill={`url(#${gradientId})`}
              // New live prices would replay the draw-in animation every minute
              isAnimationActive={!live}
              dot={
                live
                  ? (props: DotProps) => (
                      <LiveDot
                        key={`dot-${props.index}`}
                        {...props}
                        isLatest={props.payload?.time === latest.time}
                      />
                    )
                  : false
              }
              activeDot={{ r: 4, strokeWidth: 2, stroke: "var(--card)" }}
            />
            {drag && (
              <ReferenceArea
                x1={drag.from}
                x2={drag.to}
                fill="var(--color-price)"
                fillOpacity={0.12}
                stroke="var(--color-price)"
                strokeOpacity={0.4}
              />
            )}
          </AreaChart>
        </ChartContainer>
      </div>
      <div className="flex items-center justify-between gap-2 text-xs text-muted-foreground">
        <span className="hidden sm:inline">
          Drag to zoom · pinch or Ctrl+scroll · double-click to reset
        </span>
        <div className="ml-auto flex items-center gap-1">
          <Button
            type="button"
            variant="ghost"
            size="icon-xs"
            aria-label="Zoom in"
            onClick={() =>
              setZoom(
                zoomAround(
                  zoom,
                  full,
                  (domain[0] + domain[1]) / 2,
                  BUTTON_ZOOM,
                ),
              )
            }
          >
            <ZoomInIcon aria-hidden />
          </Button>
          <Button
            type="button"
            variant="ghost"
            size="icon-xs"
            aria-label="Zoom out"
            disabled={!zoom}
            onClick={() =>
              setZoom(
                zoomAround(
                  zoom,
                  full,
                  (domain[0] + domain[1]) / 2,
                  1 / BUTTON_ZOOM,
                ),
              )
            }
          >
            <ZoomOutIcon aria-hidden />
          </Button>
          <Button
            type="button"
            variant="ghost"
            size="xs"
            disabled={!zoom}
            onClick={() => setZoom(null)}
          >
            <RotateCcwIcon aria-hidden />
            Reset zoom
          </Button>
        </div>
      </div>
    </div>
  );
}

/** Points inside the zoom, plus one on each side so the line runs to the edges. */
function withinPlusEdges(data: Point[], [start, end]: Domain): Point[] {
  let from = data.findIndex((p) => p.time >= start);
  if (from === -1) from = data.length - 1;
  let to = data.length - 1;
  while (to > 0 && data[to].time > end) to--;
  return data.slice(Math.max(from - 1, 0), Math.min(to + 2, data.length));
}

type DotProps = {
  cx?: number;
  cy?: number;
  index?: number;
  payload?: Point;
};

function LiveDot({ cx, cy, isLatest }: DotProps & { isLatest: boolean }) {
  if (!isLatest || cx === undefined || cy === undefined) return <g />;
  return (
    <g>
      <circle
        cx={cx}
        cy={cy}
        r={8}
        fill="var(--color-price)"
        className="origin-center animate-ping opacity-60 [transform-box:fill-box] motion-reduce:hidden"
      />
      <circle
        cx={cx}
        cy={cy}
        r={4}
        fill="var(--color-price)"
        stroke="var(--card)"
        strokeWidth={2}
      />
    </g>
  );
}

type LineBox = { x?: number; y?: number; width?: number };

/** The latest price, as a pill on the price axis. */
function LivePriceLabel({
  viewBox,
  text,
}: {
  viewBox?: LineBox;
  text: string;
}) {
  if (!viewBox || viewBox.y === undefined) return null;
  const x = (viewBox.x ?? 0) + (viewBox.width ?? 0) + 2;
  return (
    <g>
      <rect
        x={x}
        y={viewBox.y - 9}
        width={Y_AXIS_WIDTH - 2}
        height={18}
        rx={4}
        fill="var(--color-price)"
      />
      <text
        x={x + (Y_AXIS_WIDTH - 2) / 2}
        y={viewBox.y + 3.5}
        textAnchor="middle"
        fontSize={10}
        fontWeight={600}
        fill="var(--background)"
      >
        {text}
      </text>
    </g>
  );
}

const axisMoney = new Intl.NumberFormat("en-US", {
  style: "currency",
  currency: "USD",
  notation: "compact",
  maximumSignificantDigits: 4,
});

function compact(v: number) {
  return v >= 1 ? axisMoney.format(v) : `$${v.toPrecision(3)}`;
}
