/**
 * A deposit whose outcome the browser never learned (a timeout, a 5xx, a closed tab).
 * Unit may have taken the money under its Idempotency-Key, so the next attempt, even
 * after a reload, must reuse the same key and amount or Unit could debit twice (TC008).
 * Kept per linked account until the backend answers definitively. This is a request
 * id, not a credential, so localStorage is fine here.
 */
export type PendingDeposit = { key: string; amount: string };

const storageKey = (accountId: string) => `hz-pending-deposit:${accountId}`;

export function loadPendingDeposit(
  accountId: string,
): PendingDeposit | undefined {
  try {
    const raw = window.localStorage.getItem(storageKey(accountId));
    if (!raw) return undefined;
    const value: unknown = JSON.parse(raw);
    if (
      typeof value === "object" &&
      value !== null &&
      typeof (value as PendingDeposit).key === "string" &&
      typeof (value as PendingDeposit).amount === "string"
    ) {
      return value as PendingDeposit;
    }
  } catch {
    // Storage blocked or corrupt: fall back to a fresh key
  }
  return undefined;
}

export function savePendingDeposit(accountId: string, deposit: PendingDeposit) {
  try {
    window.localStorage.setItem(storageKey(accountId), JSON.stringify(deposit));
  } catch {
    // Storage blocked: the in-memory key still covers retries on this page
  }
}

export function clearPendingDeposit(accountId: string) {
  try {
    window.localStorage.removeItem(storageKey(accountId));
  } catch {
    // Nothing to clear
  }
}
