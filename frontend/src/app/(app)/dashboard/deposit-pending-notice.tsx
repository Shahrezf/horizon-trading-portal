"use client";

import { ClockIcon } from "lucide-react";
import { useCurrentUser } from "@/components/session-provider";
import type { CurrentUser } from "@/lib/api/client";
import { useApi } from "@/lib/api/use-api";

/** The backend's settler checks Alpaca every 60 s, so polling faster gains nothing. */
const POLL_MS = 60_000;

/**
 * Shown while the onboarding deposit is still clearing (FR-03). Alpaca's sandbox
 * settles ACH in batches, which can take hours, so the user can explore meanwhile.
 */
export function DepositPendingNotice() {
  const user = useCurrentUser();
  const pendingAtLoad = user.onboarding.depositPending;
  const me = useApi<CurrentUser>(pendingAtLoad ? "/auth/me" : null, {
    refreshMs: POLL_MS,
  });
  const pending = me.data?.onboarding.depositPending ?? pendingAtLoad;
  if (!pending) return null;

  return (
    <div
      role="status"
      className="flex items-start gap-3 rounded-xl border bg-card px-4 py-3 text-sm shadow-xs"
    >
      <span className="flex size-7 shrink-0 items-center justify-center rounded-lg bg-primary/10 text-primary">
        <ClockIcon aria-hidden className="size-4" />
      </span>
      <p className="leading-snug">
        <span className="font-medium">
          Your practice deposit is on its way.
        </span>{" "}
        <span className="text-muted-foreground">
          Alpaca&apos;s sandbox clears bank transfers in batches, so it can take
          a few hours or until the next business day to reach your wallet.
        </span>
      </p>
    </div>
  );
}
