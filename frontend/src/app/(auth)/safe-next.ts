const DEFAULT_DESTINATION = "/dashboard";

/**
 * Where to go after login. Only same-site paths are allowed, so a crafted
 * /login?next=https://evil.example link cannot bounce users off-site.
 */
export function safeNext(raw: string | string[] | undefined | null): string {
  const value = Array.isArray(raw) ? raw[0] : raw;
  if (!value || !value.startsWith("/") || value.startsWith("//")) {
    return DEFAULT_DESTINATION;
  }
  if (value.includes("\\") || value.startsWith("/login")) {
    return DEFAULT_DESTINATION;
  }
  return value;
}
