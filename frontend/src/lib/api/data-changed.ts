/**
 * After a write succeeds (a trade, a deposit, a watchlist change...), every loaded
 * view reloads so the sidebar, dashboard and portfolio match at once instead of at
 * their next poll (T21). Previews and pure sign-in calls change no account data.
 */
const NO_CHANGE_PATHS = new Set([
  "/auth/login",
  "/auth/refresh",
  "/auth/logout",
  "/auth/password/forgot",
]);

export function changesData(method: string, path: string): boolean {
  if (["GET", "HEAD", "OPTIONS"].includes(method.toUpperCase())) return false;
  const bare = path.split("?")[0];
  if (bare.endsWith("/preview")) return false;
  return !NO_CHANGE_PATHS.has(bare);
}

const listeners = new Set<() => void>();

/** Called by client.ts after a successful write. */
export function notifyDataChanged(): void {
  listeners.forEach((listener) => listener());
}

/** For useApi: reload when account data changed. Returns the unsubscribe. */
export function subscribeDataChanged(listener: () => void): () => void {
  listeners.add(listener);
  return () => listeners.delete(listener);
}
