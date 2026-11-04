import { TriangleAlertIcon } from "lucide-react";
import { Badge } from "@/components/ui/badge";

/**
 * Practice-mode disclaimer (NFR-08). Must appear on every authenticated page, the
 * order review, the receipt and every advisor response. Do not remove or restyle it
 * to be less visible without team agreement.
 */
export function DisclaimerBanner() {
  return (
    <div
      role="note"
      className="flex items-start gap-3 rounded-lg border border-amber-300 bg-amber-50 px-3 py-2 text-sm text-amber-900 dark:border-amber-700 dark:bg-amber-950 dark:text-amber-200"
    >
      <TriangleAlertIcon aria-hidden className="mt-0.5 size-4 shrink-0" />
      <p className="flex flex-wrap items-center gap-x-2 gap-y-1">
        <Badge className="bg-amber-200 text-amber-950 dark:bg-amber-800 dark:text-amber-50">
          Practice mode
        </Badge>
        <span>
          All money and trades are simulated. Nothing here is financial advice.
        </span>
      </p>
    </div>
  );
}
