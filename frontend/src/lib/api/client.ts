/**
 * The only way the frontend talks to the backend. Every call goes to the same
 * origin (/api/v1/...), which the Next.js rewrite forwards to Spring Boot.
 *
 * - Auth cookies are HttpOnly and sent automatically; this code never sees them.
 * - State-changing requests carry the CSRF token in X-XSRF-TOKEN (NFR-02).
 * - 401 tries POST /auth/refresh once, retries the request, and otherwise sends
 *   the user to /login (NFR-03, TC003).
 * - Cold starts (issue #98): Render's free plan sleeps and takes about 2 minutes to
 *   wake, and Vercel's proxy answers 502/504 after 120 s. Reads (GET) wait and
 *   retry until the backend answers. Writes are never resent, since the first one
 *   may have reached the server; they fail with a "waking up" message instead.
 *   While any call is slow or waiting, {@link subscribeServerWaking} reports it so
 *   the page can explain the wait.
 * - A non-JSON response becomes a friendly error.
 */
import type { components } from "./schema";
import { changesData, notifyDataChanged } from "./data-changed";

export type ErrorCode = components["schemas"]["ProblemDetail"]["code"];
export type CurrentUser = components["schemas"]["CurrentUser"];
export type Portfolio = components["schemas"]["Portfolio"];
export type Holding = components["schemas"]["Holding"];
export type AssetQuote = components["schemas"]["AssetQuote"];
export type LinkedAccount = components["schemas"]["LinkedAccount"];
export type Wallet = components["schemas"]["Wallet"];
export type Deposit = components["schemas"]["Deposit"];

const CSRF_COOKIE = "XSRF-TOKEN";
const CSRF_HEADER = "X-XSRF-TOKEN";
const SAFE_METHODS = new Set(["GET", "HEAD", "OPTIONS"]);

// A 401 from these means "wrong password" or "session over", never "access token
// expired", so refreshing would be pointless (and refresh itself would loop).
const NO_REFRESH_PATHS = new Set([
  "/auth/login",
  "/auth/register",
  "/auth/refresh",
  "/auth/logout",
  "/auth/verify-email",
  "/auth/password/forgot",
  "/auth/password/reset",
]);

// Pages that work signed out; a failed session check there must not redirect.
// /verify-email (the emailed link) is public, but /verify-email/sent needs a session.
const PUBLIC_PAGES = [
  "/login",
  "/register",
  "/forgot-password",
  "/reset-password",
];
const PUBLIC_EXACT_PAGES = ["/verify-email"];

export class ApiError extends Error {
  constructor(
    public readonly status: number,
    message: string,
    public readonly code?: ErrorCode,
    public readonly fieldErrors?: Record<string, string>,
  ) {
    super(message);
    this.name = "ApiError";
  }
}

function readCookie(name: string): string | undefined {
  if (typeof document === "undefined") return undefined;
  const match = document.cookie
    .split("; ")
    .find((row) => row.startsWith(`${name}=`));
  return match ? decodeURIComponent(match.split("=")[1]) : undefined;
}

async function ensureCsrfToken(): Promise<string | undefined> {
  let token = readCookie(CSRF_COOKIE);
  if (!token) {
    // A GET, so it waits out a cold start; a write sent without the token would
    // only be refused as a CSRF failure.
    await fetchWakingBackend(
      "/api/v1/auth/csrf",
      { credentials: "same-origin" },
      true,
    );
    token = readCookie(CSRF_COOKIE);
  }
  return token;
}

/**
 * Refresh tokens rotate and a reused one revokes the whole session (TC005), so
 * concurrent 401s must share one refresh call instead of each sending their own.
 */
let refreshInFlight: Promise<boolean> | null = null;

function refreshSession(): Promise<boolean> {
  refreshInFlight ??= (async () => {
    try {
      const token = await ensureCsrfToken();
      const res = await fetch("/api/v1/auth/refresh", {
        method: "POST",
        headers: token ? { [CSRF_HEADER]: token } : {},
        credentials: "same-origin",
      });
      return res.ok;
    } catch {
      return false;
    } finally {
      refreshInFlight = null;
    }
  })();
  return refreshInFlight;
}

// ---- Cold-start handling (#98) ----

/** Vercel gives up after 120 s and Render needs about 2 min, so allow two tries. */
const WAKE_TIMEOUT_MS = 240_000;
/** A call slower than this shows the "waking up" notice. */
const SLOW_CALL_MS = 8_000;
const RETRY_DELAYS_MS = [2_000, 4_000, 8_000, 10_000];

const WAKING_MESSAGE =
  "The practice server is waking up. Wait a minute, then try again.";

let slowCalls = 0;
const wakingListeners = new Set<() => void>();

function setSlowCalls(delta: number) {
  slowCalls += delta;
  wakingListeners.forEach((listener) => listener());
}

/** For useSyncExternalStore: true while any API call is slow or retrying. */
export function subscribeServerWaking(listener: () => void): () => void {
  wakingListeners.add(listener);
  return () => wakingListeners.delete(listener);
}

export function isServerWaking(): boolean {
  return slowCalls > 0;
}

/**
 * The backend always answers JSON (or 204, or an empty 202). Anything else is a proxy's error page,
 * which means the backend is asleep or starting. A JSON 502 is the backend's own
 * BROKER_ERROR and is not a cold start.
 */
function isColdStartResponse(res: Response): boolean {
  if (res.status === 204 || res.status === 202) return false;
  const contentType = res.headers.get("content-type") ?? "";
  return !/application\/(problem\+)?json/.test(contentType);
}

function sleep(ms: number) {
  return new Promise((resolve) => setTimeout(resolve, ms));
}

/**
 * Sends the request. A GET that hits a sleeping backend (gateway error, HTML page
 * or network failure) is retried until it answers or WAKE_TIMEOUT_MS passes.
 * Other methods are sent once.
 */
async function fetchWakingBackend(
  url: string,
  init: RequestInit,
  retry: boolean,
): Promise<Response> {
  const deadline = Date.now() + WAKE_TIMEOUT_MS;
  for (let attempt = 0; ; attempt++) {
    let res: Response | undefined;
    try {
      res = await fetch(url, init);
    } catch (e) {
      if (init.signal?.aborted || !retry || Date.now() >= deadline) throw e;
    }
    if (res && (!retry || !isColdStartResponse(res))) return res;
    if (Date.now() >= deadline) {
      throw new ApiError(503, WAKING_MESSAGE);
    }
    await sleep(RETRY_DELAYS_MS[Math.min(attempt, RETRY_DELAYS_MS.length - 1)]);
  }
}

/** Full navigation so no signed-in state survives; replace keeps it out of history. */
function redirectToLogin() {
  if (typeof window === "undefined") return;
  const { pathname, search } = window.location;
  if (PUBLIC_PAGES.some((page) => pathname.startsWith(page))) return;
  if (PUBLIC_EXACT_PAGES.includes(pathname)) return;
  const next = encodeURIComponent(pathname + search);
  window.location.replace(`/login?next=${next}`);
}

export async function apiFetch<T>(
  path: string,
  init: RequestInit = {},
  refreshed = false,
): Promise<T> {
  const method = (init.method ?? "GET").toUpperCase();
  const headers = new Headers(init.headers);
  headers.set("Accept", "application/json");
  if (init.body && !headers.has("Content-Type")) {
    headers.set("Content-Type", "application/json");
  }
  let slow = false;
  const slowTimer = setTimeout(() => {
    slow = true;
    setSlowCalls(1);
  }, SLOW_CALL_MS);
  let res: Response;
  try {
    if (!SAFE_METHODS.has(method)) {
      const token = await ensureCsrfToken();
      if (token) headers.set(CSRF_HEADER, token);
    }
    res = await fetchWakingBackend(
      `/api/v1${path}`,
      { ...init, method, headers, credentials: "same-origin" },
      SAFE_METHODS.has(method),
    );
  } catch (e) {
    if (e instanceof ApiError || init.signal?.aborted) throw e;
    throw new ApiError(503, WAKING_MESSAGE);
  } finally {
    clearTimeout(slowTimer);
    if (slow) setSlowCalls(-1);
  }

  if (res.status === 401 && !NO_REFRESH_PATHS.has(path)) {
    if (!refreshed && (await refreshSession())) {
      return apiFetch<T>(path, init, true);
    }
    redirectToLogin();
    throw new ApiError(401, "Please log in to continue.", "UNAUTHENTICATED");
  }

  const changed = res.ok && changesData(method, path);

  // No body: 204, or 202 Accepted (forgot password answers 202 with nothing to say)
  if (res.status === 204 || res.status === 202) {
    if (changed) notifyDataChanged();
    return undefined as T;
  }

  // Errors arrive as RFC 7807 application/problem+json.
  const contentType = res.headers.get("content-type") ?? "";
  if (!/application\/(problem\+)?json/.test(contentType)) {
    throw new ApiError(res.ok ? 503 : res.status, WAKING_MESSAGE);
  }

  const body = await res.json();
  if (!res.ok) {
    throw new ApiError(
      res.status,
      body?.detail ?? "Request failed",
      body?.code,
      body?.fieldErrors,
    );
  }
  if (changed) notifyDataChanged();
  return body as T;
}

export const api = {
  get: <T>(path: string) => apiFetch<T>(path),
  post: <T>(path: string, data?: unknown, headers?: HeadersInit) =>
    apiFetch<T>(path, {
      method: "POST",
      headers,
      body: data === undefined ? undefined : JSON.stringify(data),
    }),
  put: <T>(path: string, data?: unknown) =>
    apiFetch<T>(path, {
      method: "PUT",
      body: data === undefined ? undefined : JSON.stringify(data),
    }),
  patch: <T>(path: string, data?: unknown) =>
    apiFetch<T>(path, {
      method: "PATCH",
      body: data === undefined ? undefined : JSON.stringify(data),
    }),
  delete: <T>(path: string) => apiFetch<T>(path, { method: "DELETE" }),
};
