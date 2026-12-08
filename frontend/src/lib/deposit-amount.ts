/** The most a user can add to the practice wallet in one deposit (FR-03). */
export const MAX_DEPOSIT = 1_000_000;

const AMOUNT_PATTERN = /^\d+(\.\d{1,2})?$/;

/**
 * Checks a deposit amount as typed on the onboarding Fund wallet step (FR-03, TC009). Returns the
 * message to show, or undefined when the amount can be sent. The backend checks it again.
 */
export function validateDepositAmount(raw: string): string | undefined {
  const value = raw.trim();
  if (!value) return "Enter an amount.";
  // A minus sign would otherwise fail the number pattern and get the decimal-places message (#126).
  if (value.startsWith("-")) return "Enter an amount greater than $0.00.";
  if (!AMOUNT_PATTERN.test(value)) {
    return "Use a number with at most 2 decimal places.";
  }
  const n = Number(value);
  if (n <= 0) return "Enter an amount greater than $0.00.";
  if (n > MAX_DEPOSIT) return "The most you can add at once is $1,000,000.00.";
  return undefined;
}
