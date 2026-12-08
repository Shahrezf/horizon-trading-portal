// Amount maths for the trade panel's slider and quick-amount chips (F2, FR-06, FR-07).
// The API sends money, prices and quantities as decimal strings. Everything here works
// on those strings as scaled BigInts, so no float rounding ever reaches an order amount.
// Dollars have 2 places and coin quantities 8, the same as the backend's TradeRequest.

export const USD_PLACES = 2;
export const COIN_PLACES = 8;

const ten = (n: number) => BigInt(10) ** BigInt(n);

/**
 * "12.345" at 2 places -> 1234n (extra places are cut, never rounded up).
 * Undefined for anything that is not a plain non-negative decimal.
 */
export function toUnits(value: string, places: number): bigint | undefined {
  const v = value.trim();
  const match = /^(\d*)(?:\.(\d*))?$/.exec(v);
  if (!v || v === "." || !match) return undefined;
  const whole = match[1] || "0";
  const fraction = (match[2] ?? "").slice(0, places).padEnd(places, "0");
  return BigInt(whole) * ten(places) + BigInt(fraction || "0");
}

/** 1234n at 2 places -> "12.34". Coin quantities drop trailing zeros: "0.0054". */
export function fromUnits(units: bigint, places: number): string {
  const negative = units < BigInt(0);
  const abs = negative ? -units : units;
  const whole = (abs / ten(places)).toString();
  let fraction = (abs % ten(places)).toString().padStart(places, "0");
  if (places === COIN_PLACES) fraction = fraction.replace(/0+$/, "");
  const sign = negative ? "-" : "";
  return fraction ? `${sign}${whole}.${fraction}` : `${sign}${whole}`;
}

/** Dollars (2 places) -> coins (8 places) at a price, rounded down. */
export function usdToCoins(usd: bigint, price: bigint): bigint {
  if (price <= BigInt(0)) return BigInt(0);
  // usd is cents, price is 1e-8 dollars: coins x 1e8 = cents x 1e6 x 1e8 / price
  return (usd * ten(14)) / price;
}

/** Coins (8 places) -> dollars (2 places) at a price, rounded down. */
export function coinsToUsd(coins: bigint, price: bigint): bigint {
  return (coins * price) / ten(14);
}

/** `percent` (0 to 100, whole numbers) of `max`, rounded down. 100 gives max exactly. */
export function percentOf(max: bigint, percent: number): bigint {
  const p = Math.min(100, Math.max(0, Math.round(percent)));
  return (max * BigInt(p)) / BigInt(100);
}

export type Side = "BUY" | "SELL";
export type Unit = "USD" | "COIN";

/** What the trade panel knows when it works out an amount. */
export type Limits = {
  side: Side;
  /** Cash available to spend, e.g. "2238.50" */
  cash: string | undefined;
  /** Coins held, e.g. "0.00548218" */
  held: string | undefined;
  /** The price shown on the page */
  price: string | undefined;
};

/** The slider's range: dollars of cash on a buy, coins held on a sell. */
export function sliderUnit(side: Side): Unit {
  return side === "BUY" ? "USD" : "COIN";
}

function sliderMax({ side, cash, held }: Limits): bigint {
  return side === "BUY"
    ? (toUnits(cash ?? "", USD_PLACES) ?? BigInt(0))
    : (toUnits(held ?? "", COIN_PLACES) ?? BigInt(0));
}

/** True when the slider has something to range over (some cash, or some coins). */
export function sliderEnabled(limits: Limits): boolean {
  return sliderMax(limits) > BigInt(0);
}

/**
 * The order value for a slider position: dollars on a buy, coins on a sell. 0 gives "",
 * an empty box. 100 percent of a sell is the exact quantity held, so Max leaves no dust.
 */
export function amountAtPercent(limits: Limits, percent: number): string {
  const places = limits.side === "BUY" ? USD_PLACES : COIN_PLACES;
  const units = percentOf(sliderMax(limits), percent);
  return units > BigInt(0) ? fromUnits(units, places) : "";
}

/**
 * Where the slider sits for what is typed, 0 to 100. Typing in the other unit is
 * converted at the shown price. Only positions the slider; never an order amount.
 */
export function percentForAmount(
  limits: Limits,
  unit: Unit,
  value: string,
): number {
  const max = sliderMax(limits);
  if (max <= BigInt(0)) return 0;
  const price = toUnits(limits.price ?? "", COIN_PLACES) ?? BigInt(0);
  const typed = toUnits(value, unit === "USD" ? USD_PLACES : COIN_PLACES);
  if (typed === undefined) return 0;
  // Into the slider's unit: dollars on a buy, coins on a sell
  const amount =
    limits.side === "BUY"
      ? unit === "USD"
        ? typed
        : coinsToUsd(typed, price)
      : unit === "COIN"
        ? typed
        : usdToCoins(typed, price);
  if (amount <= BigInt(0)) return 0;
  if (amount >= max) return 100;
  // Basis points first, so 0.4 percent still shows as a sliver rather than 0
  return Number((amount * BigInt(10000)) / max) / 100;
}

/** The quick-amount chips, in dollars. Each adds to the amount (F2, feedback item 6). */
export const QUICK_AMOUNTS = ["5", "10", "50", "100", "1000"] as const;

export type QuickResult = { unit: Unit; value: string } | undefined;

/**
 * The amount after adding `addUsd` dollars to what is typed, in the same unit. A buy may
 * not go past the cash (undefined: the chip is disabled). A sell is capped at the
 * holding, and reaching it switches to the exact quantity held.
 */
export function addQuickAmount(
  limits: Limits,
  unit: Unit,
  value: string,
  addUsd: string,
): QuickResult {
  const add = toUnits(addUsd, USD_PLACES) ?? BigInt(0);
  const price = toUnits(limits.price ?? "", COIN_PLACES) ?? BigInt(0);
  if (price <= BigInt(0) || add <= BigInt(0)) return undefined;
  const places = unit === "USD" ? USD_PLACES : COIN_PLACES;
  // Something unreadable in the box counts as empty: the chip starts it over
  const current = toUnits(value, places) ?? BigInt(0);

  if (limits.side === "BUY") {
    const cash = toUnits(limits.cash ?? "", USD_PLACES) ?? BigInt(0);
    if (unit === "USD") {
      const next = current + add;
      return next <= cash
        ? { unit, value: fromUnits(next, USD_PLACES) }
        : undefined;
    }
    const next = current + usdToCoins(add, price);
    return coinsToUsd(next, price) <= cash && next > BigInt(0)
      ? { unit, value: fromUnits(next, COIN_PLACES) }
      : undefined;
  }

  const held = toUnits(limits.held ?? "", COIN_PLACES) ?? BigInt(0);
  if (held <= BigInt(0)) return undefined;
  const all = { unit: "COIN" as const, value: fromUnits(held, COIN_PLACES) };
  if (unit === "COIN") {
    if (current >= held) return undefined;
    const next = current + usdToCoins(add, price);
    if (next <= BigInt(0)) return undefined;
    return next >= held ? all : { unit, value: fromUnits(next, COIN_PLACES) };
  }
  const heldUsd = coinsToUsd(held, price);
  const next = current + add;
  return next >= heldUsd ? all : { unit, value: fromUnits(next, USD_PLACES) };
}
