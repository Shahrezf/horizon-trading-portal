"use client";

import { useId } from "react";
import { Area, AreaChart, CartesianGrid, XAxis, YAxis } from "recharts";
import {
  ChartContainer,
  ChartTooltip,
  type ChartConfig,
} from "@/components/ui/chart";
import { Skeleton } from "@/components/ui/skeleton";
import { toChartNumber, type Candle, type RangeDays } from "@/lib/api/market";
import { formatPrice } from "@/lib/format";
import { cn } from "@/lib/utils";

type Point = { time: number; close: number; closeText: string };

const dayFormat = new Intl.DateTimeFormat("en-US", {
  month: "short",
  day: "numeric",
});
const hourFormat = new Intl.DateTimeFormat("en-US", { hour: "numeric" });
const fullFormat = new Intl.DateTimeFormat("en-US", {
  month: "short",
  day: "numeric",
  hour: "numeric",
  minute: "2-digit",
});

/** Change over the visible range, for the chart header. Display only. */
export function rangeChange(candles: Candle[]): string | null {
  if (candles.length < 2) return null;
  const first = toChartNumber(candles[0].open);
  const last = toChartNumber(candles[candles.length - 1].close);
  if (!first) return null;
  return (((last - first) / first) * 100).toFixed(4);
}

/** Closing prices as a gradient area chart, coloured by the direction of the range. */
export function PriceChart({
  candles,
  days,
  loading,
  className,
}: {
  candles: Candle[] | undefined;
  days: RangeDays;
  loading?: boolean;
  className?: string;
}) {
  const gradientId = useId().replace(/:/g, "");

  if (loading || !candles) {
    return <Skeleton className={cn("h-64 w-full rounded-lg", className)} />;
  }
  if (candles.length < 2) {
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

  const data: Point[] = candles.map((c) => ({
    time: c.time * 1000,
    close: toChartNumber(c.close),
    closeText: c.close,
  }));
  const change = rangeChange(candles);
  const down = change !== null && change.startsWith("-");
  const config = {
    close: { label: "Price", color: down ? "var(--loss)" : "var(--chart-1)" },
  } satisfies ChartConfig;

  return (
    <ChartContainer
      config={config}
      className={cn("aspect-auto h-64 w-full", className)}
      initialDimension={{ width: 640, height: 256 }}
      role="img"
      aria-label={`Price chart, ${data.length} points, from ${formatPrice(candles[0].open)} to ${formatPrice(candles[candles.length - 1].close)}`}
    >
      <AreaChart data={data} margin={{ top: 8, right: 4, bottom: 0, left: 4 }}>
        <defs>
          <linearGradient id={gradientId} x1="0" y1="0" x2="0" y2="1">
            <stop
              offset="0%"
              stopColor="var(--color-close)"
              stopOpacity={0.28}
            />
            <stop
              offset="100%"
              stopColor="var(--color-close)"
              stopOpacity={0}
            />
          </linearGradient>
        </defs>
        <CartesianGrid vertical={false} strokeDasharray="4 4" />
        <XAxis
          dataKey="time"
          type="number"
          scale="time"
          domain={["dataMin", "dataMax"]}
          tickLine={false}
          axisLine={false}
          tickMargin={8}
          minTickGap={48}
          tickFormatter={(t: number) =>
            days === 1 ? hourFormat.format(t) : dayFormat.format(t)
          }
        />
        <YAxis
          orientation="right"
          domain={["auto", "auto"]}
          tickLine={false}
          axisLine={false}
          width={72}
          tickFormatter={(v: number) => compact(v)}
        />
        <ChartTooltip
          cursor={{ strokeDasharray: "3 3" }}
          content={({ active, payload }) => {
            const p = payload?.[0]?.payload as Point | undefined;
            if (!active || !p) return null;
            return (
              <div className="rounded-lg bg-foreground px-2.5 py-1.5 text-xs text-background shadow-lg">
                <div className="opacity-70">{fullFormat.format(p.time)}</div>
                <div className="figure text-sm font-semibold">
                  {formatPrice(p.closeText)}
                </div>
              </div>
            );
          }}
        />
        <Area
          dataKey="close"
          type="monotone"
          stroke="var(--color-close)"
          strokeWidth={2}
          fill={`url(#${gradientId})`}
          dot={false}
          activeDot={{ r: 4, strokeWidth: 2, stroke: "var(--card)" }}
        />
      </AreaChart>
    </ChartContainer>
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
