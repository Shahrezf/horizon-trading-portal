package com.group6.horizon.common;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;

/**
 * Who is calling, for refresh sessions and the audit log. The IP already honours X-Forwarded-*
 * ({@code server.forward-headers-strategy}). Lengths match the V2 columns.
 */
public record ClientInfo(String ip, String userAgent) {

  private static final int MAX_IP = 45;
  private static final int MAX_USER_AGENT = 512;

  public static ClientInfo from(HttpServletRequest request) {
    return new ClientInfo(
        truncate(request.getRemoteAddr(), MAX_IP),
        truncate(request.getHeader(HttpHeaders.USER_AGENT), MAX_USER_AGENT));
  }

  private static String truncate(String value, int max) {
    return value == null || value.length() <= max ? value : value.substring(0, max);
  }
}
