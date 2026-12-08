"use client";

import { Fragment } from "react";
import { useCurrentUser } from "@/components/session-provider";
import type { FxRate } from "@/lib/api/market";
import { useApi } from "@/lib/api/use-api";
import { displayCurrency, setDisplay } from "@/lib/currency";

const FX_REFRESH_MS = 10 * 60_000;

/**
 * Shows every amount inside it in the currency saved on the account (G9). The setting comes
 * from GET /auth/me and the rate from GET /market/fx. The formatters in lib/format.ts read
 * both, and the pages remount when the shown currency changes, so nothing keeps a stale
 * format. Until the rate arrives, amounts stay in USD rather than show a guessed CAD figure.
 */
export function CurrencyProvider({
  children,
  usdOnly = false,
}: {
  children: React.ReactNode;
  /** Onboarding: deposits there are typed and shown in USD, whatever the setting. */
  usdOnly?: boolean;
}) {
  const user = useCurrentUser();
  const wantsCad = !usdOnly && user.displayCurrency === "CAD";
  const fx = useApi<FxRate>(wantsCad ? "/market/fx" : null, {
    refreshMs: FX_REFRESH_MS,
  });
  // Set before the children render, so their first render is already in the right currency
  setDisplay({
    currency: wantsCad ? "CAD" : "USD",
    rate: wantsCad ? fx.data?.rate : undefined,
  });
  return <Fragment key={displayCurrency()}>{children}</Fragment>;
}
