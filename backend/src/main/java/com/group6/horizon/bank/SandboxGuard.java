package com.group6.horizon.bank;

import java.net.URI;
import java.util.Set;

/**
 * Refuses any provider base URL that is not a sandbox (NFR-08). Checked at startup, so a live Unit
 * or Alpaca URL can never be configured, whatever key sits next to it. Local hosts are allowed for
 * WireMock stubs and tests.
 */
final class SandboxGuard {

  private static final Set<String> LOCAL_HOSTS = Set.of("localhost", "127.0.0.1", "wiremock");

  private SandboxGuard() {}

  static void requireSandbox(String provider, String baseUrl, String sandboxHost) {
    String host;
    String scheme;
    try {
      URI uri = URI.create(baseUrl);
      host = uri.getHost();
      scheme = uri.getScheme();
    } catch (IllegalArgumentException e) {
      throw new IllegalStateException(provider + " base URL is not a valid URL");
    }
    boolean sandbox = "https".equals(scheme) && sandboxHost.equals(host);
    boolean local = host != null && LOCAL_HOSTS.contains(host);
    if (!sandbox && !local) {
      throw new IllegalStateException(
          provider + " base URL must be the sandbox (https://" + sandboxHost + "), got " + host);
    }
  }
}
