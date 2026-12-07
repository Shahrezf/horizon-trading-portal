/**
 * The only way the frontend talks to the backend. Every call goes to the same
 * origin (/api/v1/...), which the Next.js rewrite forwards to Spring Boot.
 *
 * - Auth cookies are HttpOnly and sent automatically; this code never sees them.
 * - State-changing requests carry the CSRF token in X-XSRF-TOKEN (NFR-02).
 * - 401 tries POST /auth/refresh once, retries the request, and otherwise sends
 *   the user to /login (NFR-03, TC003).
 * - A non-JSON response (e.g. Render's cold-start page) becomes a friendly error.
 */
import type { components } from "./schema";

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
]);

// Pages that work signed out; a failed session check there must not redirect.
// /verify-email (the emailed link) is public, but /verify-email/sent needs a session.
const PUBLIC_PAGES = ["/login", "/register"];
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
    await fetch("/api/v1/auth/csrf", { credentials: "same-origin" });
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
  if (!SAFE_METHODS.has(method)) {
    const token = await ensureCsrfToken();
    if (token) headers.set(CSRF_HEADER, token);
  }

  const res = await fetch(`/api/v1${path}`, {
    ...init,
    method,
    headers,
    credentials: "same-origin",
  });

  if (res.status === 401 && !NO_REFRESH_PATHS.has(path)) {
    if (!refreshed && (await refreshSession())) {
      return apiFetch<T>(path, init, true);
    }
    redirectToLogin();
    throw new ApiError(401, "Please log in to continue.", "UNAUTHENTICATED");
  }

  if (res.status === 204) return undefined as T;

  // Errors arrive as RFC 7807 application/problem+json.
  const contentType = res.headers.get("content-type") ?? "";
  if (!/application\/(problem\+)?json/.test(contentType)) {
    throw new ApiError(
      res.ok ? 503 : res.status,
      "The server is starting up or unavailable. Try again in a minute.",
    );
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
  delete: <T>(path: string) => apiFetch<T>(path, { method: "DELETE" }),
};
