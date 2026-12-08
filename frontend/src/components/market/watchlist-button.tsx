"use client";

import { useState } from "react";
import { StarIcon } from "lucide-react";
import { toast } from "sonner";
import { Button } from "@/components/ui/button";
import { ApiError } from "@/lib/api/client";
import {
  addToWatchlist,
  removeFromWatchlist,
  useWatchlist,
} from "@/lib/api/watchlist";
import { cn } from "@/lib/utils";

/** Star toggle on the coin page: adds the coin to the dashboard watchlist (FR-09, TC017). */
export function WatchlistButton({ symbol }: { symbol: string }) {
  const watchlist = useWatchlist();
  // What the last change returned, until the list is loaded again
  const [saved, setSaved] = useState<string[]>();
  const [busy, setBusy] = useState(false);

  const symbols = saved ?? watchlist.data?.symbols;
  const upper = symbol.toUpperCase();
  const watching = symbols?.includes(upper) ?? false;

  async function toggle() {
    setBusy(true);
    try {
      const next = watching
        ? await removeFromWatchlist(upper)
        : await addToWatchlist(upper);
      setSaved(next.symbols);
      toast.success(
        watching
          ? `${upper} removed from your watchlist`
          : `${upper} added to your watchlist`,
      );
    } catch (e) {
      toast.error(
        e instanceof ApiError ? e.message : "Could not update your watchlist.",
      );
    } finally {
      setBusy(false);
    }
  }

  return (
    <Button
      variant="outline"
      size="sm"
      onClick={() => void toggle()}
      disabled={!symbols || busy}
      aria-pressed={watching}
    >
      <StarIcon
        data-icon="inline-start"
        aria-hidden
        className={cn(watching && "fill-current text-amber-500")}
      />
      {watching ? "Watching" : "Watch"}
    </Button>
  );
}
