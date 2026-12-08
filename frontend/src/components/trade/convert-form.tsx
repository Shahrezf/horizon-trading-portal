"use client";

import { useState, type FormEvent } from "react";
import { useRouter } from "next/navigation";
import {
  ArrowLeftRightIcon,
  Loader2Icon,
  TriangleAlertIcon,
} from "lucide-react";
import { DisclaimerBanner } from "@/components/disclaimer-banner";
import { Button } from "@/components/ui/button";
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
import { ToggleGroup, ToggleGroupItem } from "@/components/ui/toggle-group";
import { COIN_PLACES, type Limits, type Unit } from "@/lib/amounts";
import { ApiError } from "@/lib/api/client";
import { useMarketAssets, type AssetDetail } from "@/lib/api/market";
import type { Portfolio } from "@/lib/api/portfolio";
import {
  executeConversion,
  previewConversion,
  type ConversionPreview,
  type ConversionRequest,
} from "@/lib/api/trade";
import type { ApiState } from "@/lib/api/use-api";
import { CONVERSION_FEE_PERCENT, estimateConversion } from "@/lib/conversion";
import { enteredCurrency, toEntered } from "@/lib/currency";
import {
  formatAmount,
  formatClock,
  formatMoney,
  formatQuantity,
} from "@/lib/format";
import { cn } from "@/lib/utils";
import {
  AmountSlider,
  FxRow,
  HeldLine,
  moneyCode,
  QuickAmounts,
  Row,
  validate,
} from "./trade-controls";

const selectClass =
  "h-9 w-full min-w-0 rounded-md border border-input bg-transparent px-2.5 text-sm shadow-xs outline-none focus-visible:border-ring focus-visible:ring-[3px] focus-visible:ring-ring/50 disabled:cursor-not-allowed disabled:opacity-50 dark:bg-input/30";

/**
 * The Convert tab (F8, design agreed Dec 7): sell one coin and buy another in one step,
 * with a 0.5% fee. Like Coinbase, From starts as this page's coin and To can be any
 * listed coin; the flip button swaps them. Amounts work like Sell.
 */
export function ConvertForm({
  asset,
  portfolio,
}: {
  asset: AssetDetail | undefined;
  portfolio: ApiState<Portfolio>;
}) {
  const market = useMarketAssets();
  const coins = market.data?.assets ?? [];
  const holdings = portfolio.data?.holdings ?? [];
  const page = asset?.symbol;

  const [from, setFrom] = useState<string>();
  const [to, setTo] = useState<string>();
  const [unit, setUnit] = useState<Unit>("USD");
  const [value, setValue] = useState("");
  const [fieldError, setFieldError] = useState<string>();
  const [formError, setFormError] = useState<string>();
  const [busy, setBusy] = useState(false);
  const [review, setReview] = useState<{
    request: ConversionRequest;
    preview: ConversionPreview;
  }>();

  const heldSymbols = holdings.map((h) => h.symbol);
  // From defaults to this page's coin when you own it, else your first coin
  const fromSymbol =
    from ?? (page && heldSymbols.includes(page) ? page : heldSymbols[0]);
  // To defaults to this page's coin when converting from another, else BTC (or ETH)
  const toSymbol =
    to && to !== fromSymbol
      ? to
      : page && page !== fromSymbol
        ? page
        : fromSymbol === "BTC"
          ? "ETH"
          : "BTC";

  const fromQuote = coins.find((c) => c.symbol === fromSymbol);
  const toQuote = coins.find((c) => c.symbol === toSymbol);
  const holding = holdings.find((h) => h.symbol === fromSymbol);
  const held = holding?.quantity;
  const stale = market.data?.freshness.stale ?? asset?.freshness.stale ?? false;
  const nothingHeld = portfolio.data !== undefined && holdings.length === 0;
  const disabled = !fromSymbol || !toQuote || stale || busy;
  // Prices in the currency amounts are typed in: USD, or CAD while CAD is shown (G9)
  const fromPrice = toEntered(fromQuote?.price, COIN_PLACES);
  const limits: Limits = {
    side: "SELL",
    cash: undefined,
    held,
    price: fromPrice,
  };
  const estimate = estimateConversion(
    unit,
    value,
    fromPrice,
    toEntered(toQuote?.price, COIN_PLACES),
  );
  const money = moneyCode();
  const canFlip = heldSymbols.includes(toSymbol);

  function clearMessages() {
    setFieldError(undefined);
    setFormError(undefined);
  }

  function setAmount(next: { unit: Unit; value: string }) {
    setUnit(next.unit);
    setValue(next.value);
    clearMessages();
  }

  async function onReview(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!fromSymbol || !toSymbol) return;
    const invalid = validate(value, unit);
    setFieldError(invalid);
    setFormError(undefined);
    if (invalid) return;

    const v = value.trim();
    const request: ConversionRequest =
      unit === "USD"
        ? { fromSymbol, toSymbol, amount: v, ...enteredCurrency() }
        : { fromSymbol, toSymbol, quantity: v };
    setBusy(true);
    try {
      setReview({ request, preview: await previewConversion(request) });
    } catch (e) {
      const fields = e instanceof ApiError ? e.fieldErrors : undefined;
      const message = fields?.amount ?? fields?.quantity ?? fields?.toSymbol;
      if (message) setFieldError(message);
      else
        setFormError(
          e instanceof ApiError ? e.message : "Could not reach the server.",
        );
    } finally {
      setBusy(false);
    }
  }

  if (nothingHeld) {
    return (
      <p className="rounded-lg bg-muted p-3 text-sm text-muted-foreground">
        You don&apos;t own any coins to convert yet. Buy a coin first, then
        convert it to another here.
      </p>
    );
  }

  return (
    <>
      <form
        onSubmit={onReview}
        noValidate
        className="flex flex-col gap-4"
        aria-label="Convert coins"
      >
        <div className="flex items-end gap-2">
          <Field className="min-w-0 flex-1">
            <FieldLabel htmlFor="convert-from">From</FieldLabel>
            <select
              id="convert-from"
              className={selectClass}
              value={fromSymbol ?? ""}
              disabled={busy || heldSymbols.length === 0}
              onChange={(e) => {
                setFrom(e.target.value);
                setValue("");
                clearMessages();
              }}
            >
              {heldSymbols.map((s) => (
                <option key={s} value={s}>
                  {s}
                </option>
              ))}
            </select>
          </Field>
          <Button
            type="button"
            variant="outline"
            size="icon"
            aria-label={`Swap: convert ${toSymbol} to ${fromSymbol} instead`}
            title={
              canFlip ? "Swap From and To" : `You don't own any ${toSymbol}`
            }
            disabled={busy || !canFlip}
            onClick={() => {
              setFrom(toSymbol);
              setTo(fromSymbol);
              setValue("");
              clearMessages();
            }}
          >
            <ArrowLeftRightIcon aria-hidden />
          </Button>
          <Field className="min-w-0 flex-1">
            <FieldLabel htmlFor="convert-to">To</FieldLabel>
            <select
              id="convert-to"
              className={selectClass}
              value={toSymbol}
              disabled={busy || coins.length === 0}
              onChange={(e) => {
                setTo(e.target.value);
                clearMessages();
              }}
            >
              {coins
                .filter((c) => c.symbol !== fromSymbol)
                .map((c) => (
                  <option key={c.symbol} value={c.symbol}>
                    {c.symbol} · {c.name}
                  </option>
                ))}
            </select>
          </Field>
        </div>

        <Field data-invalid={!!fieldError}>
          <div className="flex items-center justify-between gap-2">
            <FieldLabel htmlFor="convert-value">
              {unit === "USD"
                ? `Amount to convert (${money})`
                : `Quantity (${fromSymbol ?? "coins"})`}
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
              aria-label="Convert in dollars or coins"
            >
              <ToggleGroupItem value="USD">{money}</ToggleGroupItem>
              <ToggleGroupItem value="COIN">
                {fromSymbol ?? "Coin"}
              </ToggleGroupItem>
            </ToggleGroup>
          </div>
          <Input
            id="convert-value"
            name="convert-value"
            inputMode="decimal"
            autoComplete="off"
            placeholder={unit === "USD" ? "0.00" : "0.00000000"}
            value={value}
            disabled={disabled}
            aria-invalid={!!fieldError}
            aria-describedby="convert-value-hint"
            onChange={(e) => {
              setValue(e.target.value);
              clearMessages();
            }}
          />
          <FieldDescription id="convert-value-hint" aria-live="polite">
            {estimate?.ok ? (
              <>
                ≈ {formatQuantity(estimate.toQuantity)} {toSymbol} after the{" "}
                {formatAmount(estimate.fee)} fee
              </>
            ) : estimate ? (
              `Too small to convert after the ${formatAmount("0.01")} minimum fee.`
            ) : (
              `A ${CONVERSION_FEE_PERCENT}% fee applies. Priced at live prices when you review.`
            )}
          </FieldDescription>
          <FieldError>{fieldError}</FieldError>
        </Field>

        <AmountSlider
          limits={limits}
          unit={unit}
          value={value}
          symbol={fromSymbol}
          disabled={disabled}
          onChange={setAmount}
          verb="convert"
        />
        <QuickAmounts
          limits={limits}
          unit={unit}
          value={value}
          disabled={disabled}
          onChange={setAmount}
        />

        <HeldLine
          symbol={fromSymbol}
          held={held}
          value={holding?.value}
          loading={portfolio.loading}
          showMax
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
            Prices are out of date, so converting is paused until they refresh.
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
              <Loader2Icon data-icon="inline-start" className="animate-spin" />
              Getting prices...
            </>
          ) : (
            "Preview convert"
          )}
        </Button>
      </form>

      {review && (
        <ConversionReview
          request={review.request}
          preview={review.preview}
          onClose={() => setReview(undefined)}
          onRefused={(message) => {
            setReview(undefined);
            setFormError(message);
            portfolio.reload();
          }}
        />
      )}
    </>
  );
}

/**
 * The conversion review. Like the order review, one Idempotency-Key is made when it
 * opens and reused for every confirm, so a double-click or retry converts once.
 */
function ConversionReview({
  request,
  preview,
  onClose,
  onRefused,
}: {
  request: ConversionRequest;
  preview: ConversionPreview;
  onClose: () => void;
  onRefused: (message: string) => void;
}) {
  const router = useRouter();
  const [key] = useState(() => crypto.randomUUID());
  const [submitting, setSubmitting] = useState(false);
  const [retryMessage, setRetryMessage] = useState<string>();
  const { fromSymbol: a, toSymbol: b } = preview;

  async function confirm() {
    if (submitting) return;
    setSubmitting(true);
    setRetryMessage(undefined);
    try {
      const receipt = await executeConversion(request, key);
      router.push(`/trades/conversions/${receipt.id}`);
    } catch (e) {
      setSubmitting(false);
      if (e instanceof ApiError && e.status >= 400 && e.status < 500) {
        onRefused(e.message);
      } else {
        setRetryMessage(
          "We couldn't confirm your conversion. Try again: it will not happen twice.",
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
          <DialogTitle>
            Review conversion: {a} to {b}
          </DialogTitle>
          <DialogDescription>
            Check the details, then confirm to convert in practice mode.
          </DialogDescription>
        </DialogHeader>

        <dl className="divide-y rounded-lg border text-sm">
          <Row label="You convert">
            {formatQuantity(preview.fromQuantity)} {a}
          </Row>
          <Row label="Rate">
            1 {a} = {formatQuantity(preview.rate)} {b}
            <span className="block text-xs font-normal text-muted-foreground">
              as of {formatClock(preview.priceAsOf)}
            </span>
          </Row>
          <Row label="Value">{formatMoney(preview.proceeds)}</Row>
          <Row label={`Fee (${preview.feePercent}%)`}>
            −{formatMoney(preview.fee)}
          </Row>
          <Row label="You receive" strong>
            {formatQuantity(preview.toQuantity)} {b}
          </Row>
          <Row label={`${a} after`}>
            {formatQuantity(preview.fromHoldingAfter)} {a}
          </Row>
          <Row label={`${b} after`}>
            {formatQuantity(preview.toHoldingAfter)} {b}
          </Row>
          <FxRow fxRate={preview.fxRate} />
        </dl>

        <p className="text-xs text-muted-foreground">
          Your cash doesn&apos;t change. The conversion fills at live prices
          when you confirm, which may differ slightly from these.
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
          <Button
            onClick={confirm}
            disabled={submitting}
            className={cn(submitting && "cursor-wait")}
          >
            {submitting ? (
              <>
                <Loader2Icon
                  data-icon="inline-start"
                  className="animate-spin"
                />
                Converting...
              </>
            ) : retryMessage ? (
              "Try again"
            ) : (
              "Confirm convert"
            )}
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
