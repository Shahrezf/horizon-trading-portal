package com.group6.horizon.bank;

import java.time.Instant;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * The made-up person every sandbox account is opened for (FR-02). Horizon never sends a user's real
 * name, address or SSN to Unit or Alpaca. The email and SSN are derived from the user id, so each
 * user gets their own provider accounts (both sandboxes reject a duplicate) and a retry produces
 * the same values.
 */
final class SandboxIdentity {

  static final String GIVEN_NAME = "Horizon";
  static final String FAMILY_NAME = "Practice";
  static final String OWNER_NAME = GIVEN_NAME + " " + FAMILY_NAME;
  static final String DATE_OF_BIRTH = "1990-01-01";
  static final String PHONE_DIGITS = "5555550100";
  static final String STREET = "20 N San Mateo Dr";
  static final String CITY = "San Mateo";
  static final String STATE = "CA";
  static final String POSTAL_CODE = "94401";

  private static final Pattern IPV4 = Pattern.compile("^\\d{1,3}(\\.\\d{1,3}){3}$");

  private SandboxIdentity() {}

  /** Unique per user. example.com never receives mail. */
  static String email(UUID userId) {
    return "horizon-" + userId + "@example.com";
  }

  /**
   * Nine digits starting with 7, stable per user. Unit's sandbox reserves SSNs 000000001 to
   * 000000006 for rejection scenarios; a leading 7 never hits them, so the default (approve) runs.
   */
  static String ssnDigits(UUID userId) {
    long n =
        Math.floorMod(
            userId.getMostSignificantBits() ^ userId.getLeastSignificantBits(), 100_000_000L);
    return "7" + String.format("%08d", n);
  }

  /** Alpaca wants the dashed form. */
  static String ssnDashed(UUID userId) {
    String d = ssnDigits(userId);
    return d.substring(0, 3) + "-" + d.substring(3, 5) + "-" + d.substring(5);
  }

  static AlpacaClient.NewAccount alpacaAccount(UUID userId, String clientIp) {
    String ip = clientIp != null && IPV4.matcher(clientIp).matches() ? clientIp : "127.0.0.1";
    return new AlpacaClient.NewAccount(
        email(userId),
        GIVEN_NAME,
        FAMILY_NAME,
        DATE_OF_BIRTH,
        ssnDashed(userId),
        "+1" + PHONE_DIGITS,
        STREET,
        CITY,
        STATE,
        POSTAL_CODE,
        Instant.now(),
        ip);
  }
}
