"use client";

import { useSyncExternalStore } from "react";
import { Loader2Icon } from "lucide-react";
import { isServerWaking, subscribeServerWaking } from "@/lib/api/client";

/**
 * Explains a long wait while the free-plan backend wakes up (issue #98). Shown
 * whenever an API call has taken more than a few seconds; the client keeps
 * retrying reads, so the page carries on by itself once the server answers.
 */
export function ServerWakingNotice() {
  const waking = useSyncExternalStore(
    subscribeServerWaking,
    isServerWaking,
    () => false,
  );

  return (
    <div
      role="status"
      aria-live="polite"
      className="pointer-events-none fixed inset-x-0 bottom-4 z-50 flex justify-center px-4"
    >
      {waking && (
        <div className="flex max-w-md items-start gap-3 rounded-xl border bg-card px-4 py-3 text-sm shadow-lg">
          <Loader2Icon
            aria-hidden
            className="mt-0.5 size-4 shrink-0 animate-spin text-muted-foreground"
          />
          <p className="leading-snug">
            <span className="font-medium">Waking up the practice server.</span>{" "}
            <span className="text-muted-foreground">
              It sleeps when nobody is using it, so the first visit can take up
              to 2 minutes. This page will carry on by itself.
            </span>
          </p>
        </div>
      )}
    </div>
  );
}
