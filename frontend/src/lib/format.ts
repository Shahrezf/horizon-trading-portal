// The API sends money, prices and quantities as decimal strings (see docs/openapi.yaml).
// Intl.NumberFormat formats a numeric string exactly, so these never go through a JS
// number and lose precision. Display only: never do arithmetic on the results.

const usd = new Intl.NumberFormat("en-US", {
  style: "currency",
  currency: "USD",
});

const usdSigned = new Intl.NumberFormat("en-US", {
  style: "currency",
  currency: "USD",
  signDisplay: "exceptZero",
});

const price = new Intl.NumberFormat("en-US", {
  style: "currency",
  currency: "USD",
  minimumFractionDigits: 2,
  maximumFractionDigits: 8,
});

const quantity = new Intl.NumberFormat("en-US", {
  maximumFractionDigits: 8,
});

const percent = new Intl.NumberFormat("en-US", {
  minimumFractionDigits: 2,
  maximumFractionDigits: 2,
  signDisplay: "exceptZero",
});

/** "10000.00" -> "$10,000.00" */
export function formatMoney(value: string) {
  return usd.format(value as Intl.StringNumericLiteral);
}

/** "-573.87" -> "-$573.87", "571.85" -> "+$571.85" */
export function formatSignedMoney(value: string) {
  return usdSigned.format(value as Intl.StringNumericLiteral);
}

/** "0.45120000" -> "$0.4512" */
export function formatPrice(value: string) {
  return price.format(value as Intl.StringNumericLiteral);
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

const compactUsd = new Intl.NumberFormat("en-US", {
  style: "currency",
  currency: "USD",
  notation: "compact",
  maximumFractionDigits: 2,
});

/** "1280000000000.00" -> "$1.28T", for market cap and volume */
export function formatCompactMoney(value: string) {
  return compactUsd.format(value as Intl.StringNumericLiteral);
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
