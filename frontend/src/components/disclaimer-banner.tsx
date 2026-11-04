import { ShieldAlertIcon } from "lucide-react";
import { cn } from "@/lib/utils";

/**
 * Practice-mode disclaimer (NFR-08). Must appear on every authenticated page, the
 * order review, the receipt and every advisor response. It keeps an amber accent so
 * it still reads as a notice; do not make it less visible without team agreement.
 */
export function DisclaimerBanner({ className }: { className?: string }) {
  return (
    <div
      role="note"
      className={cn(
        "flex items-center gap-3 rounded-xl border border-amber-500/30 bg-amber-500/8 px-3.5 py-2.5 text-sm shadow-xs backdrop-blur-sm",
        className,
      )}
    >
      <span className="flex size-7 shrink-0 items-center justify-center rounded-lg bg-amber-500/15 text-amber-700 dark:text-amber-400">
        <ShieldAlertIcon aria-hidden className="size-4" />
      </span>
      <p className="leading-snug">
        <span className="font-semibold text-amber-800 dark:text-amber-300">
          Practice mode.
        </span>{" "}
        <span className="text-foreground/80">
          All money and trades are simulated. Nothing here is financial advice.
        </span>
      </p>
    </div>
  );
}
