import {
  displayCurrency,
  displayRate,
  toDisplay,
  type DisplayCurrency,
} from "./currency";

// The API sends money, prices and quantities as decimal strings (see docs/openapi.yaml).
// Intl.NumberFormat formats a numeric string exactly, so these never go through a JS
// number and lose precision. Display only: never do arithmetic on the results.

// G9: money is held in USD and shown in the currency chosen in Settings. Each formatter
// below takes a USD amount and converts it exactly (lib/currency.ts) before formatting.

type Formats = {
  money: Intl.NumberFormat;
  signed: Intl.NumberFormat;
  price: Intl.NumberFormat;
  compact: Intl.NumberFormat;
};

function formats(currency: DisplayCurrency): Formats {
  return {
    money: new Intl.NumberFormat("en-US", { style: "currency", currency }),
    signed: new Intl.NumberFormat("en-US", {
      style: "currency",
      currency,
      signDisplay: "exceptZero",
    }),
    price: new Intl.NumberFormat("en-US", {
      style: "currency",
      currency,
      minimumFractionDigits: 2,
      maximumFractionDigits: 8,
    }),
    compact: new Intl.NumberFormat("en-US", {
      style: "currency",
      currency,
      notation: "compact",
      maximumFractionDigits: 2,
    }),
  };
}

const byCurrency: Record<DisplayCurrency, Formats> = {
  USD: formats("USD"),
  CAD: formats("CAD"),
};

const shown = () => byCurrency[displayCurrency()];
const literal = (value: string) => value as Intl.StringNumericLiteral;

const quantity = new Intl.NumberFormat("en-US", {
  maximumFractionDigits: 8,
});

const percent = new Intl.NumberFormat("en-US", {
  minimumFractionDigits: 2,
  maximumFractionDigits: 2,
  signDisplay: "exceptZero",
});

/** USD "10000.00" -> "$10,000.00", or "CA$13,850.00" with CAD shown */
export function formatMoney(value: string) {
  return shown().money.format(literal(toDisplay(value)));
}

/**
 * An amount already in the shown currency, such as one typed into a form or a quick-amount
 * chip: "50" -> "$50.00" or "CA$50.00". Not converted again.
 */
export function formatAmount(value: string) {
  return shown().money.format(literal(value));
}

/** "-573.87" -> "-$573.87", "571.85" -> "+$571.85" */
export function formatSignedMoney(value: string) {
  return shown().signed.format(literal(toDisplay(value)));
}

/** "0.45120000" -> "$0.4512" */
export function formatPrice(value: string) {
  const converted = toDisplay(value);
  if (converted === value) return shown().price.format(literal(value));
  // In CAD, keep the USD price's precision: "47654.12" -> "CA$67,887.84", not
  // "CA$67,887.835695", while "0.4512" keeps its 4 places
  return convertedPrice(decimalsOf(value)).format(literal(converted));
}

/** Places after the point, ignoring trailing zeros, from 2 to 8. */
function decimalsOf(value: string) {
  const fraction = value.split(".")[1]?.replace(/0+$/, "") ?? "";
  return Math.min(8, Math.max(2, fraction.length));
}

const convertedPrices = new Map<number, Intl.NumberFormat>();

function convertedPrice(places: number) {
  let format = convertedPrices.get(places);
  if (!format) {
    format = new Intl.NumberFormat("en-US", {
      style: "currency",
      currency: "CAD",
      minimumFractionDigits: 2,
      maximumFractionDigits: places,
    });
    convertedPrices.set(places, format);
  }
  return format;
}

/** A price already in the shown currency (see {@link formatAmount}). */
export function formatEnteredPrice(value: string) {
  return shown().price.format(literal(value));
}

/** "0.15000000" -> "0.15" */
export function formatQuantity(value: string) {
  return quantity.format(value as Intl.StringNumericLiteral);
}

/** "1.25" -> "+1.25%" (the API's Percent is already in percent, not a fraction) */
export function formatPercent(value: string) {
  return `${percent.format(value as Intl.StringNumericLiteral)}%`;
}

/** True for a negative decimal string such as "-0.8000". */
export function isNegative(value: string) {
  return value.trim().startsWith("-");
}

/** "1280000000000.00" -> "$1.28T", for market cap and volume */
export function formatCompactMoney(value: string) {
  return shown().compact.format(literal(toDisplay(value)));
}

const clock = new Intl.DateTimeFormat("en-US", {
  hour: "numeric",
  minute: "2-digit",
});

/** ISO date-time -> "2:05 PM" in the viewer's time zone */
export function formatClock(iso: string) {
  return clock.format(new Date(iso));
}

const dateTime = new Intl.DateTimeFormat("en-US", {
  dateStyle: "medium",
  timeStyle: "medium",
});

/** ISO date-time -> "Dec 7, 2026, 2:05:09 PM" in the viewer's time zone */
export function formatDateTime(iso: string) {
  return dateTime.format(new Date(iso));
}

const axisFormats = new Map<string, Intl.NumberFormat>();

function axisFormat(currency: DisplayCurrency, style: "price" | "value") {
  const key = currency + "-" + style;
  let format = axisFormats.get(key);
  if (!format) {
    format = new Intl.NumberFormat("en-US", {
      style: "currency",
      currency,
      notation: "compact",
      ...(style === "price"
        ? { maximumSignificantDigits: 4 }
        : { maximumFractionDigits: 1 }),
    });
    axisFormats.set(key, format);
  }
  return format;
}

/**
 * A chart axis tick, from a USD number: "$65.01K", or "CA$90.04K" with CAD shown. Ticks are
 * already rounded numbers, so a float is fine here (G9). `price` keeps 4 significant digits
 * and shows prices under 1 in full; `value` keeps one decimal for portfolio totals.
 */
export function formatAxisMoney(usd: number, style: "price" | "value") {
  const v = usd * Number(displayRate() ?? 1);
  const format = axisFormat(displayCurrency(), style);
  if (style === "price" && v < 1) {
    const symbol = format.formatToParts(0).find((p) => p.type === "currency");
    return (symbol?.value ?? "$") + v.toPrecision(3);
  }
  return format.format(v);
}
