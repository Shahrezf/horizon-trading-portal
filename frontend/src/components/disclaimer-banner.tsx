/**
 * Practice-mode disclaimer (NFR-08). Must appear on every authenticated page, the
 * order review, the receipt and every advisor response. Do not remove or restyle it
 * to be less visible without team agreement.
 */
export function DisclaimerBanner() {
  return (
    <div
      role="note"
      className="rounded-md border border-amber-300 bg-amber-50 px-3 py-2 text-sm text-amber-900 dark:border-amber-700 dark:bg-amber-950 dark:text-amber-200"
    >
      Practice mode: all money and trades are simulated. Nothing here is
      financial advice.
    </div>
  );
}
