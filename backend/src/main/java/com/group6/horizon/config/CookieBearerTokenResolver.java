package com.group6.horizon.config;

import com.group6.horizon.auth.CookieService;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Set;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;

/**
 * Reads the access JWT from the HttpOnly {@code hz_access} cookie; the browser never handles the
 * token (NFR-01).
 *
 * <p>Ignored on the auth endpoints. Spring rejects a request carrying an invalid or expired token
 * with 401 even on public routes, so without this an expired access cookie would block the very
 * refresh that renews it.
 */
public class CookieBearerTokenResolver implements BearerTokenResolver {

  private static final Set<String> IGNORED_PATHS =
      Set.of(
          "/api/v1/auth/register",
          "/api/v1/auth/login",
          "/api/v1/auth/refresh",
          "/api/v1/auth/logout",
          "/api/v1/auth/verify-email",
          "/api/v1/auth/csrf");

  @Override
  public String resolve(HttpServletRequest request) {
    if (IGNORED_PATHS.contains(request.getRequestURI())) {
      return null;
    }
    Cookie[] cookies = request.getCookies();
    if (cookies == null) {
      return null;
    }
    for (Cookie cookie : cookies) {
      if (CookieService.ACCESS_COOKIE.equals(cookie.getName()) && !cookie.getValue().isBlank()) {
        return cookie.getValue();
      }
    }
    return null;
  }
}
