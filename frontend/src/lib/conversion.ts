// Conversion estimate for the Convert tab (F8). The same rounding as the backend's
// ConversionService, on decimal strings as scaled BigInts: proceeds down to the cent,
// the 0.5% fee up to the cent (at least $0.01), the To quantity down to 8 places.
// Display only: the review always shows the backend's own preview.

import {
  COIN_PLACES,
  coinsToUsd,
  fromUnits,
  toUnits,
  USD_PLACES,
  usdToCoins,
  type Unit,
} from "@/lib/amounts";

/** The fee shown on the Convert tab, as the backend charges it: 0.5%. */
export const CONVERSION_FEE_PERCENT = "0.5";

export type ConversionEstimate =
  | {
      ok: true;
      fromQuantity: string;
      proceeds: string;
      fee: string;
      toQuantity: string;
    }
  | { ok: false; reason: "too-small" };

/**
 * What converting `value` (dollars or coins of the From coin) would give at these
 * prices. Undefined when the input or a price is not usable yet.
 */
export function estimateConversion(
  unit: Unit,
  value: string,
  fromPrice: string | undefined,
  toPrice: string | undefined,
): ConversionEstimate | undefined {
  const a = fromPrice ? toUnits(fromPrice, COIN_PLACES) : undefined;
  const b = toPrice ? toUnits(toPrice, COIN_PLACES) : undefined;
  if (!a || !b) return undefined;
  const entered =
    unit === "USD" ? toUnits(value, USD_PLACES) : toUnits(value, COIN_PLACES);
  if (entered === undefined || entered <= BigInt(0)) return undefined;

  const fromQuantity = unit === "USD" ? usdToCoins(entered, a) : entered;
  const proceeds = coinsToUsd(fromQuantity, a);
  // 0.5% of the cents, rounded up, at least one cent
  const thousand = BigInt(1000);
  let fee = (proceeds * BigInt(5) + thousand - BigInt(1)) / thousand;
  if (fee < BigInt(1)) fee = BigInt(1);
  const net = proceeds - fee;
  const toQuantity = net > BigInt(0) ? usdToCoins(net, b) : BigInt(0);
  if (net < BigInt(1) || toQuantity <= BigInt(0)) {
    return { ok: false, reason: "too-small" };
  }
  return {
    ok: true,
    fromQuantity: fromUnits(fromQuantity, COIN_PLACES),
    proceeds: fromUnits(proceeds, USD_PLACES),
    fee: fromUnits(fee, USD_PLACES),
    toQuantity: fromUnits(toQuantity, COIN_PLACES),
  };
}
