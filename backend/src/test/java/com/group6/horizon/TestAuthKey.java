package com.group6.horizon;

import java.security.SecureRandom;
import java.util.Base64;
import org.springframework.test.context.DynamicPropertyRegistry;

/** A random JWT signing key per test run, so no key is ever committed. */
public final class TestAuthKey {

  private static final String KEY = randomKey();

  private TestAuthKey() {}

  public static void register(DynamicPropertyRegistry registry) {
    registry.add("app.auth.signing-key", () -> KEY);
  }

  private static String randomKey() {
    byte[] bytes = new byte[48];
    new SecureRandom().nextBytes(bytes);
    return Base64.getEncoder().encodeToString(bytes);
  }
}
