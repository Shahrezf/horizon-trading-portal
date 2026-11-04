"use client";

import { RefreshCwIcon } from "lucide-react";
import { Button } from "@/components/ui/button";
import type { ApiError } from "@/lib/api/client";

/** Inline error for a card whose request failed, with a retry. */
export function LoadError({
  error,
  onRetry,
  what = "market data",
}: {
  error: ApiError;
  onRetry: () => void;
  what?: string;
}) {
  return (
    <div
      role="alert"
      className="flex flex-col items-start gap-3 rounded-lg border border-dashed p-4 text-sm"
    >
      <div>
        <p className="font-medium">Couldn&apos;t load {what}.</p>
        <p className="text-muted-foreground">{error.message}</p>
      </div>
      <Button variant="outline" size="sm" onClick={onRetry}>
        <RefreshCwIcon data-icon="inline-start" />
        Try again
      </Button>
    </div>
  );
}
