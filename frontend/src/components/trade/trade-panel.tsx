"use client";

import { useRef, useState, type FormEvent, type ReactNode } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import {
  CoinsIcon,
  Loader2Icon,
  TriangleAlertIcon,
  WalletIcon,
} from "lucide-react";
import { DisclaimerBanner } from "@/components/disclaimer-banner";
import { Button } from "@/components/ui/button";
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/components/ui/card";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import {
  Field,
  FieldDescription,
  FieldError,
  FieldLabel,
} from "@/components/ui/field";
import { Input } from "@/components/ui/input";
import { Skeleton } from "@/components/ui/skeleton";
import { Slider } from "@/components/ui/slider";
import { Tabs, TabsList, TabsTrigger } from "@/components/ui/tabs";
import { ToggleGroup, ToggleGroupItem } from "@/components/ui/toggle-group";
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
import { ApiError, type Wallet } from "@/lib/api/client";
import type { AssetDetail } from "@/lib/api/market";
import {
  executeTrade,
  previewTrade,
  type Side,
  type TradePreview,
  type TradeRequest,
} from "@/lib/api/trade";
import type { Portfolio } from "@/lib/api/portfolio";
import { useApi, type ApiState } from "@/lib/api/use-api";
import {
  formatClock,
  formatMoney,
  formatPrice,
  formatQuantity,
} from "@/lib/format";

const WALLET_REFRESH_MS = 60_000;

/** Same limits as the backend's TradeRequest, so most mistakes never leave the page. */
function validate(value: string, unit: Unit): string | undefined {
  const v = value.trim();
  if (!v) return unit === "USD" ? "Enter an amount." : "Enter a quantity.";
  const places = unit === "USD" ? 2 : 8;
  if (!new RegExp(`^\\d+(\\.\\d{0,${places}})?$`).test(v)) {
    return unit === "USD"
      ? "Enter a dollar amount with up to 2 decimal places."
      : "Enter a quantity with up to 8 decimal places.";
  }
  if (Number(v) <= 0) {
    return unit === "USD"
      ? "Amount must be more than 0.00."
      : "Quantity must be more than 0.";
  }
  if (unit === "USD" && Number(v) > 1_000_000) {
    return "Amount can be at most $1,000,000.00.";
  }
  return undefined;
}

function toOrder(
  symbol: string,
  side: Side,
  unit: Unit,
  value: string,
): TradeRequest {
  const v = value.trim();
  return unit === "USD"
    ? { symbol, side, amount: v }
    : { symbol, side, quantity: v };
}

/**
 * Buy/sell panel on the asset page (FR-06, FR-07, T14). "Review order" asks the backend
 * for a preview at its own price; confirming in the review executes it.
 */
export function TradePanel({
  asset,
  portfolio,
}: {
  asset: AssetDetail | undefined;
  /** The page's GET /portfolio, for "You own" and Max on a sell (FR-04, F1) */
  portfolio: ApiState<Portfolio>;
}) {
  const wallet = useApi<Wallet>("/wallet", { refreshMs: WALLET_REFRESH_MS });
  const [side, setSide] = useState<Side>("BUY");
  const [unit, setUnit] = useState<Unit>("USD");
  const [value, setValue] = useState("");
  const [fieldError, setFieldError] = useState<string>();
  const [formError, setFormError] = useState<string>();
  const [busy, setBusy] = useState(false);
  const [review, setReview] = useState<{
    order: TradeRequest;
    preview: TradePreview;
  }>();

  const symbol = asset?.symbol;
  const stale = asset?.freshness.stale ?? false;
  const noWallet =
    wallet.error?.code === "ACCOUNT_NOT_FOUND" || wallet.error?.status === 404;
  const disabled = !asset || stale || noWallet || busy;
  const holding = portfolio.data?.holdings.find((h) => h.symbol === symbol);
  const held = holding?.quantity;
  const limits: Limits = {
    side,
    cash: wallet.data?.buyingPower,
    held,
    price: asset?.price,
  };

  /** Slider, chips and Max set the amount and its unit together. */
  function setAmount(next: { unit: Unit; value: string }) {
    setUnit(next.unit);
    setValue(next.value);
    setFieldError(undefined);
    setFormError(undefined);
  }

  async function onReview(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!symbol) return;
    const invalid = validate(value, unit);
    setFieldError(invalid);
    setFormError(undefined);
    if (invalid) return;

    const order = toOrder(symbol, side, unit, value);
    setBusy(true);
    try {
      setReview({ order, preview: await previewTrade(order) });
    } catch (e) {
      const fields = e instanceof ApiError ? e.fieldErrors : undefined;
      const message = fields?.amount ?? fields?.quantity;
      if (message) setFieldError(message);
      else
        setFormError(
          e instanceof ApiError ? e.message : "Could not reach the server.",
        );
    } finally {
      setBusy(false);
    }
  }

  return (
    <Card>
      <CardHeader>
        <CardTitle>Trade {symbol}</CardTitle>
        <CardDescription>Practice orders with simulated money.</CardDescription>
      </CardHeader>
      <CardContent>
        <form
          onSubmit={onReview}
          noValidate
          className="flex flex-col gap-4"
          aria-label={`Trade ${symbol ?? ""}`}
        >
          <Tabs
            value={side}
            onValueChange={(v) => {
              setSide(v as Side);
              setFieldError(undefined);
              setFormError(undefined);
            }}
          >
            <TabsList className="w-full">
              <TabsTrigger value="BUY">Buy</TabsTrigger>
              <TabsTrigger value="SELL">Sell</TabsTrigger>
            </TabsList>
          </Tabs>

          <Field data-invalid={!!fieldError}>
            <div className="flex items-center justify-between gap-2">
              <FieldLabel htmlFor="trade-value">
                {unit === "USD"
                  ? side === "BUY"
                    ? "Amount to spend (USD)"
                    : "Amount to sell (USD)"
                  : `Quantity (${symbol ?? "coins"})`}
              </FieldLabel>
              <ToggleGroup
                type="single"
                size="sm"
                variant="outline"
                value={unit}
                onValueChange={(v) => {
                  if (!v) return;
                  setUnit(v as Unit);
                  setValue("");
                  setFieldError(undefined);
                }}
                aria-label="Order in dollars or coins"
              >
                <ToggleGroupItem value="USD">USD</ToggleGroupItem>
                <ToggleGroupItem value="COIN">
                  {symbol ?? "Coin"}
                </ToggleGroupItem>
              </ToggleGroup>
            </div>
            <Input
              id="trade-value"
              name="trade-value"
              inputMode="decimal"
              autoComplete="off"
              placeholder={unit === "USD" ? "0.00" : "0.00000000"}
              value={value}
              disabled={disabled}
              aria-invalid={!!fieldError}
              aria-describedby="trade-value-hint"
              onChange={(e) => {
                setValue(e.target.value);
                setFieldError(undefined);
                setFormError(undefined);
              }}
            />
            <FieldDescription id="trade-value-hint">
              <Estimate asset={asset} unit={unit} value={value} />
            </FieldDescription>
            <FieldError>{fieldError}</FieldError>
          </Field>

          <AmountSlider
            limits={limits}
            unit={unit}
            value={value}
            symbol={symbol}
            disabled={disabled}
            onChange={setAmount}
          />
          <QuickAmounts
            limits={limits}
            unit={unit}
            value={value}
            disabled={disabled}
            onChange={setAmount}
          />

          {side === "BUY" && (
            <CashLine wallet={wallet.data} loading={wallet.loading} />
          )}
          <HeldLine
            symbol={symbol}
            held={held}
            value={holding?.value}
            loading={portfolio.loading}
            showMax={side === "SELL"}
            disabled={disabled}
            onMax={() => {
              if (held) setAmount({ unit: "COIN", value: held });
            }}
          />

          {stale && (
            <p className="flex items-start gap-2 rounded-lg bg-amber-50 p-3 text-xs text-amber-900 dark:bg-amber-950 dark:text-amber-200">
              <TriangleAlertIcon
                aria-hidden
                className="mt-0.5 size-3.5 shrink-0"
              />
              Prices are out of date, so trading is paused until they refresh.
            </p>
          )}
          {noWallet && (
            <p className="rounded-lg bg-muted p-3 text-xs text-muted-foreground">
              Link a bank and fund your practice wallet to start trading.{" "}
              <Link
                href="/onboarding"
                className="font-medium text-foreground underline underline-offset-4"
              >
                Set up your wallet
              </Link>
            </p>
          )}
          {formError && (
            <p role="alert" className="text-sm text-destructive">
              {formError}
            </p>
          )}

          <Button type="submit" className="w-full" disabled={disabled}>
            {busy ? (
              <>
                <Loader2Icon
                  data-icon="inline-start"
                  className="animate-spin"
                />
                Getting a price...
              </>
            ) : (
              "Review order"
            )}
          </Button>
        </form>
      </CardContent>

      {review && (
        <OrderReview
          order={review.order}
          preview={review.preview}
          onClose={() => setReview(undefined)}
          onRefused={(message) => {
            setReview(undefined);
            setFormError(message);
            wallet.reload();
            portfolio.reload();
          }}
        />
      )}
    </Card>
  );
}

const SNAP_POINTS = [25, 50, 75, 100];
const SNAP_DISTANCE = 2;

/**
 * Drag to pick a share of your cash (buy) or coins (sell), F2. The slider and the amount
 * box follow each other. Dragging near 25, 50, 75 or 100 percent snaps to it; the arrow
 * keys still move one percent at a time, and Page Up and Down ten.
 */
function AmountSlider({
  limits,
  unit,
  value,
  symbol,
  disabled,
  onChange,
}: {
  limits: Limits;
  unit: Unit;
  value: string;
  symbol: string | undefined;
  disabled: boolean;
  onChange: (next: { unit: Unit; value: string }) => void;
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
      ? `${shown} percent, ${formatMoney(amount)}`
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
            : `Share of your ${symbol ?? "coins"} to sell`,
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
                : `Sell ${p} percent of your ${symbol ?? "coins"}`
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
function QuickAmounts({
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
            aria-label={`Add ${formatMoney(usd)}`}
          >
            +{formatMoney(usd).replace(".00", "")}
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

/** A rough conversion while typing. Display only: the backend prices the order. */
function Estimate({
  asset,
  unit,
  value,
}: {
  asset: AssetDetail | undefined;
  unit: Unit;
  value: string;
}) {
  const n = Number(value.trim());
  const price = asset ? Number(asset.price) : 0;
  if (!asset || !value.trim() || !Number.isFinite(n) || n <= 0 || price <= 0) {
    return <>Priced at the live market price when you review the order.</>;
  }
  return unit === "USD" ? (
    <>
      About {formatQuantity((n / price).toFixed(8))} {asset.symbol} at{" "}
      {formatPrice(asset.price)}
    </>
  ) : (
    <>
      About {formatMoney((n * price).toFixed(2))} at {formatPrice(asset.price)}
    </>
  );
}

function HeldLine({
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

function CashLine({
  wallet,
  loading,
}: {
  wallet: Wallet | undefined;
  loading: boolean;
}) {
  if (loading) return <Skeleton className="h-5 w-40" />;
  if (!wallet) return null;
  return (
    <p className="flex items-center gap-2 text-sm text-muted-foreground">
      <WalletIcon aria-hidden className="size-4" />
      Cash available:{" "}
      <span className="figure font-medium text-foreground">
        {formatMoney(wallet.buyingPower)}
      </span>
    </p>
  );
}

/**
 * The order review (FR-07, TC013). One Idempotency-Key is made when it opens and sent
 * with every confirm, so a double-click or a retry after a lost response fills the
 * order once (TC025). The confirm button is also disabled while a request is out.
 */
function OrderReview({
  order,
  preview,
  onClose,
  onRefused,
}: {
  order: TradeRequest;
  preview: TradePreview;
  onClose: () => void;
  /** The backend refused the order; nothing was traded. */
  onRefused: (message: string) => void;
}) {
  const router = useRouter();
  const [key] = useState(() => crypto.randomUUID());
  const [submitting, setSubmitting] = useState(false);
  // Set when the outcome is unknown (network error, 5xx): retrying is safe with the key
  const [retryMessage, setRetryMessage] = useState<string>();
  const buy = preview.side === "BUY";

  async function confirm() {
    if (submitting) return;
    setSubmitting(true);
    setRetryMessage(undefined);
    try {
      const receipt = await executeTrade(order, key);
      router.push(`/trades/${receipt.id}`);
    } catch (e) {
      setSubmitting(false);
      if (e instanceof ApiError && e.status >= 400 && e.status < 500) {
        onRefused(e.message);
      } else {
        setRetryMessage(
          "We couldn't confirm your order. Try again: it will not be placed twice.",
        );
      }
    }
  }

  return (
    <Dialog
      open
      onOpenChange={(open) => {
        if (!open && !submitting) onClose();
      }}
    >
      <DialogContent showCloseButton={!submitting}>
        <DialogHeader>
          <DialogTitle>Review {buy ? "buy" : "sell"} order</DialogTitle>
          <DialogDescription>
            Check the details, then confirm to place this practice order.
          </DialogDescription>
        </DialogHeader>

        <dl className="divide-y rounded-lg border text-sm">
          <Row label="Order">
            {buy ? "Buy" : "Sell"} {preview.symbol}
          </Row>
          <Row label="Quantity">
            {formatQuantity(preview.quantity)} {preview.symbol}
          </Row>
          <Row label="Price">
            {formatPrice(preview.price)}
            <span className="block text-xs font-normal text-muted-foreground">
              as of {formatClock(preview.priceAsOf)}
            </span>
          </Row>
          <Row label={buy ? "Total cost" : "You receive"} strong>
            {formatMoney(preview.total)}
          </Row>
          <Row label="Cash after">{formatMoney(preview.cashAfter)}</Row>
          <Row label={`${preview.symbol} after`}>
            {formatQuantity(preview.holdingAfter)} {preview.symbol}
          </Row>
        </dl>

        <p className="text-xs text-muted-foreground">
          No fees in practice mode. The order fills at the live price when you
          confirm, which may differ slightly from this one.
        </p>
        <DisclaimerBanner />

        {retryMessage && (
          <p role="alert" className="text-sm text-destructive">
            {retryMessage}
          </p>
        )}

        <DialogFooter>
          <Button variant="outline" onClick={onClose} disabled={submitting}>
            Cancel
          </Button>
          <Button onClick={confirm} disabled={submitting}>
            {submitting ? (
              <>
                <Loader2Icon
                  data-icon="inline-start"
                  className="animate-spin"
                />
                Placing order...
              </>
            ) : retryMessage ? (
              "Try again"
            ) : (
              `Confirm ${buy ? "buy" : "sell"}`
            )}
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}

function Row({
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
