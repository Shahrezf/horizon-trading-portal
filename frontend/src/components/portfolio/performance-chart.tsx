"use client";

import { useId } from "react";
import { Area, AreaChart, CartesianGrid, XAxis, YAxis } from "recharts";
import {
  ChartContainer,
  ChartTooltip,
  type ChartConfig,
} from "@/components/ui/chart";
import { toChartNumber } from "@/lib/api/market";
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

/** Portfolio value over time as a gradient area chart. */
export function PerformanceChart({ points }: { points: PortfolioPoint[] }) {
  const gradientId = useId().replace(/:/g, "");
  const data = points.map((p) => ({
    t: Date.parse(`${p.date}T00:00:00Z`),
    value: toChartNumber(p.value),
    text: p.value,
  }));
  const config = {
    value: { label: "Value", color: "var(--chart-1)" },
  } satisfies ChartConfig;

  return (
    <ChartContainer
      config={config}
      className="aspect-auto h-56 w-full"
      initialDimension={{ width: 640, height: 224 }}
      role="img"
      aria-label={`Portfolio value from ${formatMoney(points[0].value)} to ${formatMoney(points[points.length - 1].value)} over ${points.length} days`}
    >
      <AreaChart data={data} margin={{ top: 8, right: 4, bottom: 0, left: 4 }}>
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
          dataKey="t"
          type="number"
          scale="time"
          domain={["dataMin", "dataMax"]}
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
          width={56}
          tickFormatter={(v: number) => compactUsd.format(v)}
        />
        <ChartTooltip
          cursor={{ strokeDasharray: "3 3" }}
          content={({ active, payload }) => {
            const p = payload?.[0]?.payload as
              (typeof data)[number] | undefined;
            if (!active || !p) return null;
            return (
              <div className="rounded-lg bg-foreground px-2.5 py-1.5 text-xs text-background shadow-lg">
                <div className="opacity-70">{day.format(p.t)}</div>
                <div className="figure text-sm font-semibold">
                  {formatMoney(p.text)}
                </div>
              </div>
            );
          }}
        />
        <Area
          dataKey="value"
          type="monotone"
          stroke="var(--color-value)"
          strokeWidth={2}
          fill={`url(#${gradientId})`}
          dot={false}
          activeDot={{ r: 4, strokeWidth: 2, stroke: "var(--card)" }}
        />
      </AreaChart>
    </ChartContainer>
  );
}
