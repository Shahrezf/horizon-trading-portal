"use client";

import { ToggleGroup, ToggleGroupItem } from "@/components/ui/toggle-group";
import { RANGES, type RangeDays } from "@/lib/api/market";

/** Segmented 1D / 7D / 1M / 3M control for price charts. */
export function RangeSwitcher({
  value,
  onChange,
}: {
  value: RangeDays;
  onChange: (days: RangeDays) => void;
}) {
  return (
    <ToggleGroup
      type="single"
      size="sm"
      value={String(value)}
      onValueChange={(v) => {
        // Radix sends "" when the active item is clicked again; keep the current range
        if (v) onChange(Number(v) as RangeDays);
      }}
      aria-label="Chart range"
      className="rounded-lg bg-muted p-0.5"
    >
      {RANGES.map((r) => (
        <ToggleGroupItem
          key={r.days}
          value={String(r.days)}
          aria-label={`Show ${r.label}`}
          className="rounded-md px-3 text-xs font-medium text-muted-foreground data-[state=on]:bg-card data-[state=on]:text-foreground data-[state=on]:shadow-sm"
        >
          {r.label}
        </ToggleGroupItem>
      ))}
    </ToggleGroup>
  );
}
