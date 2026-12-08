package com.group6.horizon.auth;

import com.group6.horizon.audit.AuditEvent;
import com.group6.horizon.audit.AuditLogService;
import com.group6.horizon.audit.AuditRateLimiter;
import com.group6.horizon.audit.AuditRateLimiter.Key;
import com.group6.horizon.common.ApiException;
import com.group6.horizon.common.ClientInfo;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Refuses a login after too many recent failures for that email or from that IP (F3, NFR-09).
 * Counted from the LOGIN_FAILED audit rows. Runs before the password check, so a correct password
 * is refused too until the window passes: that is what stops guessing. Unknown emails count the
 * same as known ones, so the limit reveals nothing about which accounts exist.
 */
@Component
@EnableConfigurationProperties(LoginLimitProperties.class)
class LoginThrottle {

  private final AuditRateLimiter limiter;
  private final AuditLogService audit;
  private final LoginLimitProperties properties;

  LoginThrottle(AuditRateLimiter limiter, AuditLogService audit, LoginLimitProperties properties) {
    this.limiter = limiter;
    this.audit = audit;
    this.properties = properties;
  }

  /** Throws 429 RATE_LIMITED, audited as LOGIN_RATE_LIMITED, when over either limit. */
  void check(String email, ClientInfo client) {
    Optional<Duration> byEmail =
        limiter.retryAfter(
            AuditEvent.LOGIN_FAILED,
            Key.EMAIL,
            email,
            properties.maxPerEmail(),
            properties.window());
    Optional<Duration> byIp =
        limiter.retryAfter(
            AuditEvent.LOGIN_FAILED,
            Key.IP,
            client.ip(),
            properties.maxPerIp(),
            properties.window());
    Optional<Duration> wait =
        byEmail.isPresent() && byIp.isPresent()
            ? Optional.of(max(byEmail.get(), byIp.get()))
            : byEmail.or(() -> byIp);
    if (wait.isEmpty()) {
      return;
    }
    audit.record(
        AuditEvent.LOGIN_RATE_LIMITED,
        null,
        Map.of("email", email, "limit", byEmail.isPresent() ? "email" : "ip"),
        client.ip());
    throw ApiException.rateLimited("Too many failed sign-in attempts.", wait.get());
  }

  private static Duration max(Duration a, Duration b) {
    return a.compareTo(b) >= 0 ? a : b;
  }
}
