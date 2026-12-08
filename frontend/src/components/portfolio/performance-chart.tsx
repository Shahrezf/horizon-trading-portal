"use client";

import { useId } from "react";
import {
  Area,
  AreaChart,
  CartesianGrid,
  ReferenceArea,
  XAxis,
  YAxis,
} from "recharts";
import {
  useChartZoom,
  withinPlusEdges,
  ZoomControls,
} from "@/components/charts/chart-zoom";
import {
  ChartContainer,
  ChartTooltip,
  type ChartConfig,
} from "@/components/ui/chart";
import { toChartNumber } from "@/lib/api/market";
import type { Domain } from "@/lib/chart-zoom";
import { formatMoney } from "@/lib/format";
import type { PortfolioPoint } from "@/lib/api/portfolio";

const day = new Intl.DateTimeFormat("en-US", {
  month: "short",
  day: "numeric",
  timeZone: "UTC",
});

const compactUsd = new Intl.NumberFormat("en-US", {
  style: "currency",
  currency: "USD",
  notation: "compact",
  maximumFractionDigits: 1,
});

const MARGIN = { top: 8, right: 4, bottom: 0, left: 4 };
const Y_AXIS_WIDTH = 56;

/**
 * Portfolio value over time as a gradient area chart, with the same zoom as the price
 * charts: drag, pinch or Ctrl+scroll, the buttons, double-click to reset (G6).
 */
export function PerformanceChart({ points }: { points: PortfolioPoint[] }) {
  const gradientId = useId().replace(/:/g, "");
  const data = points.map((p) => ({
    time: Date.parse(`${p.date}T00:00:00Z`),
    value: toChartNumber(p.value),
    text: p.value,
  }));
  const full: Domain = [data[0].time, data[data.length - 1].time];
  const { wrapperProps, zoom, domain, drag, zoomIn, zoomOut, reset } =
    useChartZoom(full, {
      left: MARGIN.left,
      nonPlotWidth: MARGIN.left + MARGIN.right + Y_AXIS_WIDTH,
    });
  const visible = zoom ? withinPlusEdges(data, zoom) : data;
  const config = {
    value: { label: "Value", color: "var(--chart-1)" },
  } satisfies ChartConfig;

  return (
    <div className="flex flex-col gap-2">
      <div {...wrapperProps}>
        <ChartContainer
          config={config}
          className="aspect-auto h-56 w-full"
          initialDimension={{ width: 640, height: 224 }}
          role="img"
          aria-label={`Portfolio value${zoom ? ", zoomed in" : ""}, from ${formatMoney(points[0].value)} to ${formatMoney(points[points.length - 1].value)} over ${points.length} days`}
        >
          <AreaChart data={visible} margin={MARGIN}>
            <defs>
              <linearGradient id={gradientId} x1="0" y1="0" x2="0" y2="1">
                <stop
                  offset="0%"
                  stopColor="var(--color-value)"
                  stopOpacity={0.25}
                />
                <stop
                  offset="100%"
                  stopColor="var(--color-value)"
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
              tickFormatter={(t: number) => day.format(t)}
            />
            <YAxis
              orientation="right"
              domain={([min, max]: readonly number[]) => {
                // Pad by a tenth of the range (or 2% of the value when it is flat)
                const pad = Math.max((max - min) * 0.1, max * 0.02, 1);
                return [Math.max(0, min - pad), max + pad];
              }}
              tickLine={false}
              axisLine={false}
              width={Y_AXIS_WIDTH}
              tickFormatter={(v: number) => compactUsd.format(v)}
            />
            {!drag && (
              <ChartTooltip
                cursor={{ strokeDasharray: "3 3" }}
                content={({ active, payload }) => {
                  const p = payload?.[0]?.payload as
                    (typeof data)[number] | undefined;
                  if (!active || !p) return null;
                  return (
                    <div className="rounded-lg bg-foreground px-2.5 py-1.5 text-xs text-background shadow-lg">
                      <div className="opacity-70">{day.format(p.time)}</div>
                      <div className="figure text-sm font-semibold">
                        {formatMoney(p.text)}
                      </div>
                    </div>
                  );
                }}
              />
            )}
            <Area
              dataKey="value"
              type="monotone"
              stroke="var(--color-value)"
              strokeWidth={2}
              fill={`url(#${gradientId})`}
              dot={false}
              activeDot={{ r: 4, strokeWidth: 2, stroke: "var(--card)" }}
            />
            {drag && (
              <ReferenceArea
                x1={drag.from}
                x2={drag.to}
                fill="var(--color-value)"
                fillOpacity={0.12}
                stroke="var(--color-value)"
                strokeOpacity={0.4}
              />
            )}
          </AreaChart>
        </ChartContainer>
      </div>
      <ZoomControls
        zoomed={zoom !== null}
        onZoomIn={zoomIn}
        onZoomOut={zoomOut}
        onReset={reset}
      />
    </div>
  );
}
