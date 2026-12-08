// Showing amounts in USD or CAD (G9). Money is always held and priced in USD; with CAD
// chosen in Settings, every USD amount is shown in CAD at the rate from GET /market/fx,
// and amounts typed into the trade, convert and deposit forms are sent as CAD for the
// backend to convert. The maths is exact: decimal strings as scaled BigInts, never floats.

export type DisplayCurrency = "USD" | "CAD";

type Display = { currency: DisplayCurrency; rate: string | undefined };

// Set by CurrencyProvider before anything inside it renders. The formatters in
// lib/format.ts read it, so every page follows the setting without passing it down.
let display: Display = { currency: "USD", rate: undefined };

export function setDisplay(next: Display) {
  display = next;
}

/** The currency amounts are shown in. CAD only once a rate is known. */
export function displayCurrency(): DisplayCurrency {
  return display.currency === "CAD" && display.rate ? "CAD" : "USD";
}

/** CAD per 1 USD while CAD is shown, else undefined. */
export function displayRate(): string | undefined {
  return displayCurrency() === "CAD" ? display.rate : undefined;
}

const DECIMAL = /^(-?)(\d*)(?:\.(\d*))?$/;
const ten = (n: number) => BigInt(10) ** BigInt(n);

type Scaled = { units: bigint; places: number };

function parse(value: string): Scaled | undefined {
  const match = DECIMAL.exec(value.trim());
  if (!match || (!match[2] && !match[3])) return undefined;
  const fraction = match[3] ?? "";
  const units = BigInt(`${match[2] || "0"}${fraction}` || "0");
  return { units: match[1] ? -units : units, places: fraction.length };
}

function print({ units, places }: Scaled): string {
  const negative = units < BigInt(0);
  const abs = negative ? -units : units;
  const whole = (abs / ten(places)).toString();
  const fraction = places
    ? `.${(abs % ten(places)).toString().padStart(places, "0")}`
    : "";
  return `${negative ? "-" : ""}${whole}${fraction}`;
}

/**
 * "12.50" x "1.385000" -> "17.31250000000", exactly. Anything that is not a plain
 * decimal (say "1e-7" from a chart axis) goes through a JS number instead: display only.
 */
export function multiply(a: string, b: string): string {
  const x = parse(a);
  const y = parse(b);
  if (!x || !y) return String(Number(a) * Number(b));
  return print({ units: x.units * y.units, places: x.places + y.places });
}

/** Cuts a decimal string to `places`, towards zero: "17.3125" at 2 -> "17.31". */
export function truncate(value: string, places: number): string {
  const v = parse(value);
  if (!v) return value;
  if (v.places <= places) return print(v);
  // BigInt division truncates towards zero, so a negative never grows
  return print({ units: v.units / ten(v.places - places), places });
}

/** A USD amount in the shown currency, exactly. Unchanged while USD is shown. */
export function toDisplay(usd: string): string {
  const rate = displayRate();
  return rate ? multiply(usd, rate) : usd;
}

/**
 * A USD limit (cash, a price) in the currency typed into a form, cut to `places`.
 * Rounding down keeps a typed maximum within the USD it stands for: the backend
 * converts CAD back to USD rounding down as well.
 */
export function toEntered(
  usd: string | undefined,
  places: number,
): string | undefined {
  if (usd === undefined) return undefined;
  const rate = displayRate();
  return rate ? truncate(multiply(usd, rate), places) : usd;
}

/** The `currency` field for a form's amount: CAD while CAD is shown, else none. */
export function enteredCurrency(): { currency: "CAD" } | Record<string, never> {
  return displayCurrency() === "CAD" ? { currency: "CAD" } : {};
}
