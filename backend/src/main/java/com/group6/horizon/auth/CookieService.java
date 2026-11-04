package com.group6.horizon.auth;

import com.group6.horizon.config.AuthProperties;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

/**
 * Sets and clears the auth cookies (NFR-01). Both are HttpOnly and SameSite=Lax; Secure follows
 * {@code app.security.secure-cookies}, which is off only for plain-http local dev.
 */
@Component
public class CookieService {

  public static final String ACCESS_COOKIE = "hz_access";
  public static final String REFRESH_COOKIE = "hz_refresh";
  static final String ACCESS_PATH = "/";
  static final String REFRESH_PATH = "/api/v1/auth";

  private final AuthProperties properties;
  private final boolean secure;

  public CookieService(
      AuthProperties properties, @Value("${app.security.secure-cookies:true}") boolean secure) {
    this.properties = properties;
    this.secure = secure;
  }

  public void setSession(HttpServletResponse response, String accessToken, String refreshToken) {
    add(response, cookie(ACCESS_COOKIE, accessToken, ACCESS_PATH, properties.accessTtl()));
    add(response, cookie(REFRESH_COOKIE, refreshToken, REFRESH_PATH, properties.refreshTtl()));
  }

  public void clear(HttpServletResponse response) {
    add(response, cookie(ACCESS_COOKIE, "", ACCESS_PATH, Duration.ZERO));
    add(response, cookie(REFRESH_COOKIE, "", REFRESH_PATH, Duration.ZERO));
  }

  private ResponseCookie cookie(String name, String value, String path, Duration maxAge) {
    return ResponseCookie.from(name, value)
        .httpOnly(true)
        .secure(secure)
        .sameSite("Lax")
        .path(path)
        .maxAge(maxAge)
        .build();
  }

  private static void add(HttpServletResponse response, ResponseCookie cookie) {
    response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
  }
}
