package com.group6.horizon.audit;

/**
 * {@code audit_log.event_type} values. Auth slice of T16, banking (T11), trades (T13), conversions
 * (F8), admin (FR-12).
 */
public enum AuditEvent {
  LOGIN_FAILED,
  /** A login refused before the password check: too many recent failures (F3). */
  LOGIN_RATE_LIMITED,
  CSRF_REJECTED,
  /** A signed-in or anonymous request refused with 403 for lack of rights (not CSRF). */
  FORBIDDEN,
  REFRESH_REUSE,
  LOGOUT,
  /** "Sign out of all devices" on the settings page (F5). */
  LOGOUT_ALL,
  PROFILE_UPDATED,
  PASSWORD_CHANGED,
  /** Wrong current password on the settings page; limited like failed logins (F5). */
  PASSWORD_CHANGE_FAILED,
  EMAIL_VERIFICATION_SENT,
  EMAIL_VERIFIED,
  EMAIL_VERIFICATION_FAILED,
  /** Forgot password asked for, known email or not (F4). Also what its rate limit counts. */
  PASSWORD_RESET_REQUESTED,
  PASSWORD_RESET,
  PASSWORD_RESET_FAILED,
  BANK_LINKED,
  DEPOSIT_COMPLETED,
  DEPOSIT_FAILED,
  TRADE_EXECUTED,
  TRADE_REJECTED,
  /** Coin-to-coin conversion (F8). */
  CONVERSION_EXECUTED,
  CONVERSION_REJECTED,
  /** ADMIN_EMAILS gave an account the ADMIN role, or took it away (FR-12). */
  ADMIN_ROLE_GRANTED,
  ADMIN_ROLE_REVOKED,
  /** An admin rebuilt the demo account from the admin page (FR-12). */
  ADMIN_DEMO_RESET
}
