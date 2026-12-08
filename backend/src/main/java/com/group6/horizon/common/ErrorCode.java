package com.group6.horizon.common;

/**
 * Stable machine-readable error codes, sent as the {@code code} member of every ProblemDetail. The
 * frontend switches on these, never on the message. Mirrors {@code ProblemDetail.code} in
 * docs/openapi.yaml.
 */
public enum ErrorCode {
  VALIDATION_FAILED,
  UNAUTHENTICATED,
  SESSION_REVOKED,
  INVALID_CREDENTIALS,
  EMAIL_TAKEN,
  EMAIL_ALREADY_VERIFIED,
  VERIFICATION_TOKEN_INVALID,
  VERIFICATION_TOKEN_EXPIRED,
  RESET_TOKEN_INVALID,
  RESET_TOKEN_EXPIRED,
  CSRF_INVALID,
  FORBIDDEN,
  NOT_FOUND,
  UNKNOWN_ASSET,
  ACCOUNT_NOT_FOUND,
  RATE_LIMITED,
  BANK_PROVIDER_ERROR, // Unit sandbox failed
  BROKER_ERROR, // Alpaca sandbox failed
  INSUFFICIENT_FUNDS,
  INSUFFICIENT_HOLDINGS,
  PRICE_STALE,
  FX_RATE_STALE, // an amount typed in CAD while the USD to CAD rate is stale (G9)
  IDEMPOTENCY_KEY_REUSED,
  DEMO_NOT_CONFIGURED, // admin demo reset without DEMO_EMAIL / DEMO_PASSWORD
  INTERNAL_ERROR
}
