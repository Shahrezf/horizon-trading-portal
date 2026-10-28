/**
 * The only way the frontend talks to the backend. Every call goes to the same
 * origin (/api/v1/...), which the Next.js rewrite forwards to Spring Boot.
 *
 * - Auth cookies are HttpOnly and sent automatically; this code never sees them.
 * - State-changing requests carry the CSRF token in X-XSRF-TOKEN (NFR-02).
 * - 401 sends the user to /login (TC003).
 * - A non-JSON response (e.g. Render's cold-start page) becomes a friendly error.
 */

const CSRF_COOKIE = "XSRF-TOKEN";
const CSRF_HEADER = "X-XSRF-TOKEN";
const SAFE_METHODS = new Set(["GET", "HEAD", "OPTIONS"]);

export class ApiError extends Error {
  constructor(
    public readonly status: number,
    message: string,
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

export async function apiFetch<T>(
  path: string,
  init: RequestInit = {},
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

  if (res.status === 401) {
    if (
      typeof window !== "undefined" &&
      !window.location.pathname.startsWith("/login")
    ) {
      window.location.assign("/login");
    }
    throw new ApiError(401, "Please log in to continue.");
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
      body?.fieldErrors,
    );
  }
  return body as T;
}

export const api = {
  get: <T>(path: string) => apiFetch<T>(path),
  post: <T>(path: string, data?: unknown) =>
    apiFetch<T>(path, {
      method: "POST",
      body: data === undefined ? undefined : JSON.stringify(data),
    }),
  put: <T>(path: string, data?: unknown) =>
    apiFetch<T>(path, {
      method: "PUT",
      body: data === undefined ? undefined : JSON.stringify(data),
    }),
  delete: <T>(path: string) => apiFetch<T>(path, { method: "DELETE" }),
};
