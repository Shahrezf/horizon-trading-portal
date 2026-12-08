"use client";

import { useRef, type ReactNode } from "react";
import { CoinsIcon } from "lucide-react";
import { Button } from "@/components/ui/button";
import { Skeleton } from "@/components/ui/skeleton";
import { Slider } from "@/components/ui/slider";
import {
  addQuickAmount,
  amountAtPercent,
  percentForAmount,
  QUICK_AMOUNTS,
  sliderEnabled,
  sliderUnit,
  type Limits,
  type Unit,
} from "@/lib/amounts";
import { displayCurrency } from "@/lib/currency";
import { formatAmount, formatMoney, formatQuantity } from "@/lib/format";

// Controls shared by the Buy/Sell form and the Convert form (F2, F8).

/** Same limits as the backend's TradeRequest, so most mistakes never leave the page. */
export function validate(value: string, unit: Unit): string | undefined {
  const v = value.trim();
  if (!v) return unit === "USD" ? "Enter an amount." : "Enter a quantity.";
  const places = unit === "USD" ? 2 : 8;
  if (!new RegExp(`^\\d+(\\.\\d{0,${places}})?$`).test(v)) {
    return unit === "USD"
      ? "Enter an amount with up to 2 decimal places."
      : "Enter a quantity with up to 8 decimal places.";
  }
  if (Number(v) <= 0) {
    return unit === "USD"
      ? "Amount must be more than 0.00."
      : "Quantity must be more than 0.";
  }
  if (unit === "USD" && Number(v) > 1_000_000) {
    return `Amount can be at most ${formatAmount("1000000")}.`;
  }
  return undefined;
}

const SNAP_POINTS = [25, 50, 75, 100];
const SNAP_DISTANCE = 2;

/**
 * Drag to pick a share of your cash (buy) or coins (sell), F2. The slider and the amount
 * box follow each other. Dragging near 25, 50, 75 or 100 percent snaps to it; the arrow
 * keys still move one percent at a time, and Page Up and Down ten.
 */
export function AmountSlider({
  limits,
  unit,
  value,
  symbol,
  disabled,
  onChange,
  verb = "sell",
}: {
  limits: Limits;
  unit: Unit;
  value: string;
  symbol: string | undefined;
  disabled: boolean;
  onChange: (next: { unit: Unit; value: string }) => void;
  /** What a SELL-side slider does to the coins: "sell" or "convert" (F8). */
  verb?: string;
}) {
  const dragging = useRef(false);
  const enabled = sliderEnabled(limits);
  const percent = percentForAmount(limits, unit, value);
  const buy = limits.side === "BUY";
  const shown = Math.round(percent);
  // Announce what is in the box when it is in the slider's unit, else the slider's amount
  const amount =
    unit === sliderUnit(limits.side) && percent > 0
      ? value.trim()
      : amountAtPercent(limits, shown);
  const valueText = !amount
    ? `${shown} percent`
    : buy
      ? `${shown} percent, ${formatAmount(amount)}`
      : `${shown} percent, ${formatQuantity(amount)} ${symbol ?? ""}`.trim();

  function pick(p: number) {
    onChange({
      unit: sliderUnit(limits.side),
      value: amountAtPercent(limits, p),
    });
  }

  return (
    <div className="flex flex-col gap-2">
      <Slider
        min={0}
        max={100}
        step={1}
        value={[percent]}
        disabled={disabled || !enabled}
        onPointerDown={() => (dragging.current = true)}
        onPointerUp={() => (dragging.current = false)}
        onValueChange={([p]) => {
          const snap = dragging.current
            ? SNAP_POINTS.find((s) => Math.abs(s - p) <= SNAP_DISTANCE)
            : undefined;
          pick(snap ?? p);
        }}
        thumbProps={{
          "aria-label": buy
            ? "Share of your cash to spend"
            : `Share of your ${symbol ?? "coins"} to ${verb}`,
          "aria-valuetext": valueText,
        }}
      />
      <div className="flex justify-between text-xs text-muted-foreground">
        {[0, ...SNAP_POINTS].map((p) => (
          <button
            key={p}
            type="button"
            className="figure rounded px-1 hover:text-foreground disabled:pointer-events-none disabled:opacity-50"
            disabled={disabled || !enabled}
            onClick={() => pick(p)}
            aria-label={
              buy
                ? `Spend ${p} percent of your cash`
                : `${verb[0].toUpperCase()}${verb.slice(1)} ${p} percent of your ${symbol ?? "coins"}`
            }
          >
            {p}%
          </button>
        ))}
      </div>
    </div>
  );
}

/** +$5 to +$1,000 chips that add to the amount, and Clear (F2, feedback item 6). */
export function QuickAmounts({
  limits,
  unit,
  value,
  disabled,
  onChange,
}: {
  limits: Limits;
  unit: Unit;
  value: string;
  disabled: boolean;
  onChange: (next: { unit: Unit; value: string }) => void;
}) {
  return (
    <div
      role="group"
      aria-label="Add to the amount"
      className="flex flex-wrap gap-1.5"
    >
      {QUICK_AMOUNTS.map((usd) => {
        const next = addQuickAmount(limits, unit, value, usd);
        return (
          <Button
            key={usd}
            type="button"
            variant="outline"
            size="sm"
            className="figure h-7 px-2"
            disabled={disabled || !next}
            onClick={() => next && onChange(next)}
            aria-label={`Add ${formatAmount(usd)}`}
          >
            +{formatAmount(usd).replace(".00", "")}
          </Button>
        );
      })}
      <Button
        type="button"
        variant="ghost"
        size="sm"
        className="h-7 px-2"
        disabled={disabled || !value}
        onClick={() => onChange({ unit, value: "" })}
      >
        Clear
      </Button>
    </div>
  );
}

export function HeldLine({
  symbol,
  held,
  value,
  loading,
  showMax,
  disabled,
  onMax,
}: {
  symbol: string | undefined;
  /** Quantity held, or undefined for none. */
  held: string | undefined;
  /** What the holding is worth at the current price. */
  value: string | undefined;
  loading: boolean;
  showMax: boolean;
  disabled: boolean;
  onMax: () => void;
}) {
  if (loading) return <Skeleton className="h-5 w-40" />;
  return (
    <p className="flex items-center gap-2 text-sm text-muted-foreground">
      <CoinsIcon aria-hidden className="size-4 shrink-0" />
      <span className="min-w-0 flex-1">
        You own{" "}
        <span className="figure font-medium whitespace-nowrap text-foreground">
          {held ? formatQuantity(held) : "0"} {symbol}
        </span>
        {held && value && (
          <span className="figure whitespace-nowrap">
            {" "}
            (≈ {formatMoney(value)})
          </span>
        )}
      </span>
      {held && showMax && (
        <Button
          type="button"
          variant="ghost"
          size="sm"
          className="h-7 shrink-0"
          disabled={disabled}
          onClick={onMax}
        >
          Max
        </Button>
      )}
    </p>
  );
}

/**
 * On a review or receipt for an amount entered in CAD (G9): the rate it was converted at.
 * Nothing for an amount entered in USD.
 */
export function FxRow({ fxRate }: { fxRate: string | null | undefined }) {
  if (!fxRate) return null;
  return (
    <Row label="Exchange rate">
      1 USD = {formatQuantity(fxRate)} CAD
      <span className="block text-xs font-normal text-muted-foreground">
        Entered in CAD, settled in USD
      </span>
    </Row>
  );
}

/** The currency code for the amount box and its toggle: USD, or CAD while CAD is shown. */
export function moneyCode() {
  return displayCurrency();
}

export function Row({
  label,
  strong,
  children,
}: {
  label: string;
  strong?: boolean;
  children: ReactNode;
}) {
  return (
    <div className="flex items-start justify-between gap-4 px-3 py-2">
      <dt className="text-muted-foreground">{label}</dt>
      <dd
        className={
          strong ? "figure text-right font-semibold" : "figure text-right"
        }
      >
        {children}
      </dd>
    </div>
  );
}
