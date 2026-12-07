"use client";

import { Cell, Label, Pie, PieChart } from "recharts";
import {
  ChartContainer,
  ChartTooltip,
  type ChartConfig,
} from "@/components/ui/chart";
import type { Portfolio } from "@/lib/api/client";

/** The parts of a portfolio the chart needs, so a cash-only wallet fits too. */
export type PortfolioValue = Pick<
  Portfolio,
  "holdings" | "cashBalance" | "holdingsValue" | "totalValue"
>;
import { toChartNumber } from "@/lib/api/market";
import { formatMoney } from "@/lib/format";

const COLORS = [
  "var(--chart-1)",
  "var(--chart-2)",
  "var(--chart-3)",
  "var(--chart-4)",
  "var(--chart-5)",
];

/** Donut of holdings and cash by value, with a legend that states each share. */
export function AllocationChart({ portfolio }: { portfolio: PortfolioValue }) {
  const slices = [
    ...portfolio.holdings.map((h) => ({ name: h.symbol, value: h.value })),
    { name: "Cash", value: portfolio.cashBalance },
  ].map((s, i) => ({
    ...s,
    amount: toChartNumber(s.value),
    color:
      s.name === "Cash" ? "var(--muted-foreground)" : COLORS[i % COLORS.length],
  }));
  const total = toChartNumber(portfolio.totalValue) || 1;
  const config = Object.fromEntries(
    slices.map((s) => [s.name, { label: s.name, color: s.color }]),
  ) satisfies ChartConfig;

  return (
    <div className="flex flex-col items-center gap-4 sm:flex-row lg:flex-col xl:flex-row">
      <ChartContainer
        config={config}
        className="aspect-square h-44 shrink-0"
        initialDimension={{ width: 176, height: 176 }}
      >
        <PieChart>
          <ChartTooltip
            content={({ active, payload }) => {
              const p = payload?.[0]?.payload as
                (typeof slices)[number] | undefined;
              if (!active || !p) return null;
              return (
                <div className="rounded-lg bg-foreground px-2.5 py-1.5 text-xs text-background shadow-lg">
                  <div className="font-medium">{p.name}</div>
                  <div className="figure">{formatMoney(p.value)}</div>
                </div>
              );
            }}
          />
          <Pie
            data={slices}
            dataKey="amount"
            nameKey="name"
            innerRadius="62%"
            outerRadius="100%"
            paddingAngle={2}
            stroke="var(--card)"
            strokeWidth={2}
          >
            {slices.map((s) => (
              <Cell key={s.name} fill={s.color} />
            ))}
            <Label
              position="center"
              content={({ viewBox }) => {
                if (!viewBox || !("cx" in viewBox)) return null;
                const { cx = 0, cy = 0 } = viewBox;
                return (
                  <text
                    x={cx}
                    y={cy}
                    textAnchor="middle"
                    dominantBaseline="middle"
                  >
                    <tspan
                      x={cx}
                      y={cy - 6}
                      className="fill-foreground text-base font-semibold"
                    >
                      {portfolio.holdings.length}
                    </tspan>
                    <tspan
                      x={cx}
                      y={cy + 12}
                      className="fill-muted-foreground text-xs"
                    >
                      {portfolio.holdings.length === 1 ? "coin" : "coins"}
                    </tspan>
                  </text>
                );
              }}
            />
          </Pie>
        </PieChart>
      </ChartContainer>
      <ul className="grid w-full gap-2 text-sm">
        {slices.map((s) => (
          <li key={s.name} className="flex items-center gap-2">
            <span
              aria-hidden
              className="size-2.5 shrink-0 rounded-sm"
              style={{ background: s.color }}
            />
            <span className="font-medium">{s.name}</span>
            <span className="figure ml-auto text-muted-foreground">
              {((s.amount / total) * 100).toFixed(1)}%
            </span>
          </li>
        ))}
      </ul>
    </div>
  );
}
