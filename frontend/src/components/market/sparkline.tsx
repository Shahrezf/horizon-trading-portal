"use client";

import { useId } from "react";
import { Area, AreaChart, YAxis } from "recharts";
import { ChartContainer, type ChartConfig } from "@/components/ui/chart";
import { toChartNumber } from "@/lib/api/market";
import { cn } from "@/lib/utils";

/** 7-day trend line for tables and cards. Decorative: the price and change are shown as text. */
export function Sparkline({
  points,
  down,
  className,
}: {
  /** Price strings, oldest first */
  points: string[];
  down: boolean;
  className?: string;
}) {
  const gradientId = useId().replace(/:/g, "");
  if (points.length < 2) return <div className={className} />;

  const data = points.map((p, i) => ({ i, price: toChartNumber(p) }));
  const config = {
    price: { color: down ? "var(--loss)" : "var(--gain)" },
  } satisfies ChartConfig;

  return (
    <ChartContainer
      config={config}
      aria-hidden
      className={cn("aspect-auto h-10 w-28", className)}
      initialDimension={{ width: 112, height: 40 }}
    >
      <AreaChart data={data} margin={{ top: 2, right: 0, bottom: 2, left: 0 }}>
        <defs>
          <linearGradient id={gradientId} x1="0" y1="0" x2="0" y2="1">
            <stop
              offset="0%"
              stopColor="var(--color-price)"
              stopOpacity={0.25}
            />
            <stop
              offset="100%"
              stopColor="var(--color-price)"
              stopOpacity={0}
            />
          </linearGradient>
        </defs>
        <YAxis hide domain={["dataMin", "dataMax"]} />
        <Area
          dataKey="price"
          type="monotone"
          stroke="var(--color-price)"
          strokeWidth={1.5}
          fill={`url(#${gradientId})`}
          isAnimationActive={false}
          dot={false}
        />
      </AreaChart>
    </ChartContainer>
  );
}
