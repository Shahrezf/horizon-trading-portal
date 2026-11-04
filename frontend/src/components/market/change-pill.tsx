import { ArrowDownRightIcon, ArrowUpRightIcon } from "lucide-react";
import { formatPercent, isNegative } from "@/lib/format";
import { cn } from "@/lib/utils";

/** Signed percent change with an arrow, so colour is never the only cue. */
export function ChangePill({
  value,
  period = "24 hours",
  className,
}: {
  /** API Percent string, e.g. "-0.8000" */
  value: string;
  period?: string;
  className?: string;
}) {
  const down = isNegative(value);
  const Arrow = down ? ArrowDownRightIcon : ArrowUpRightIcon;
  return (
    <span
      className={cn(
        "figure inline-flex items-center gap-0.5 rounded-md px-1.5 py-0.5 text-xs font-medium",
        down ? "bg-loss-soft text-loss" : "bg-gain-soft text-gain",
        className,
      )}
    >
      <Arrow aria-hidden className="size-3.5" />
      {formatPercent(value)}
      <span className="sr-only"> in {period}</span>
    </span>
  );
}

/** Text colour for a signed decimal string. */
export function trendColor(value: string) {
  return isNegative(value) ? "text-loss" : "text-gain";
}
