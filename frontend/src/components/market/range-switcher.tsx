"use client";

import { ToggleGroup, ToggleGroupItem } from "@/components/ui/toggle-group";
import { RANGES, type ChartRange, type RangeDays } from "@/lib/api/market";

/**
 * Segmented 1D / 7D / 1M / 3M control for price charts. With `withLive`, a "Live" item
 * comes first (the coin page, F7). `only` limits it to some of the day ranges (the
 * Portfolio chart offers 7D, 1M and 3M, G6).
 */
export function RangeSwitcher<T extends ChartRange = RangeDays>({
  value,
  onChange,
  withLive,
  only,
}: {
  value: T;
  onChange: (range: T) => void;
  withLive?: boolean;
  only?: readonly number[];
}) {
  const items = [
    ...(withLive ? [{ value: "live", label: "Live" }] : []),
    ...RANGES.filter((r) => !only || only.includes(r.days)).map((r) => ({
      value: String(r.days),
      label: r.label,
    })),
  ];
  return (
    <ToggleGroup
      type="single"
      size="sm"
      value={String(value)}
      onValueChange={(v) => {
        // Radix sends "" when the active item is clicked again; keep the current range
        if (v) onChange((v === "live" ? v : Number(v)) as T);
      }}
      aria-label="Chart range"
      className="rounded-lg bg-muted p-0.5"
    >
      {items.map((r) => (
        <ToggleGroupItem
          key={r.value}
          value={r.value}
          aria-label={`Show ${r.label}`}
          className="rounded-md px-3 text-xs font-medium text-muted-foreground data-[state=on]:bg-card data-[state=on]:text-foreground data-[state=on]:shadow-sm"
        >
          {r.label}
        </ToggleGroupItem>
      ))}
    </ToggleGroup>
  );
}
