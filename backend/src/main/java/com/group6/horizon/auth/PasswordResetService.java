package com.group6.horizon.auth;

import com.group6.horizon.audit.AuditEvent;
import com.group6.horizon.audit.AuditLogService;
import com.group6.horizon.audit.AuditRateLimiter;
import com.group6.horizon.audit.AuditRateLimiter.Key;
import com.group6.horizon.common.ApiException;
import com.group6.horizon.common.ClientInfo;
import com.group6.horizon.common.ErrorCode;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Forgot password (F4, FR-01, NFR-03). Asking for a link always looks the same from outside, so it
 * never reveals which emails have accounts. Tokens are 32 random bytes; only their SHA-256 digest
 * is stored. A reset is single use, sets a new BCrypt hash and signs out every device.
 */
@Service
@EnableConfigurationProperties(PasswordResetProperties.class)
public class PasswordResetService {

  /** Published inside the transaction; {@link PasswordResetMailer} sends it after commit. */
  public record PasswordResetEmailRequested(
      UUID userId, UUID tokenId, String email, String displayName, String rawToken) {}

  private static final int TOKEN_BYTES = 32;
  private static final Duration HOUR = Duration.ofHours(1);

  private final PasswordResetTokenRepository tokens;
  private final UserRepository users;
  private final TokenService sessions;
  private final PasswordEncoder passwordEncoder;
  private final AuditLogService audit;
  private final AuditRateLimiter limiter;
  private final ApplicationEventPublisher events;
  private final PasswordResetProperties properties;
  private final Clock clock;
  private final SecureRandom random = new SecureRandom();

  public PasswordResetService(
      PasswordResetTokenRepository tokens,
      UserRepository users,
      TokenService sessions,
      PasswordEncoder passwordEncoder,
      AuditLogService audit,
      AuditRateLimiter limiter,
      ApplicationEventPublisher events,
      PasswordResetProperties properties,
      Clock clock) {
    this.tokens = tokens;
    this.users = users;
    this.sessions = sessions;
    this.passwordEncoder = passwordEncoder;
    this.audit = audit;
    this.limiter = limiter;
    this.events = events;
    this.properties = properties;
    this.clock = clock;
  }

  /**
   * "Forgot password?": emails a reset link if the account exists. Limited per email and per IP
   * whether or not it exists, and every request is audited as PASSWORD_RESET_REQUESTED, which is
   * also what the limits count.
   */
  @Transactional
  public void requestReset(String rawEmail, ClientInfo client) {
    String email = rawEmail.trim().toLowerCase(Locale.ROOT);
    Optional<Duration> wait =
        Stream.of(
                limiter.retryAfter(
                    AuditEvent.PASSWORD_RESET_REQUESTED,
                    Key.EMAIL,
                    email,
                    1,
                    properties.cooldown()),
                limiter.retryAfter(
                    AuditEvent.PASSWORD_RESET_REQUESTED,
                    Key.EMAIL,
                    email,
                    properties.maxPerHour(),
                    HOUR),
                limiter.retryAfter(
                    AuditEvent.PASSWORD_RESET_REQUESTED,
                    Key.IP,
                    client.ip(),
                    properties.maxPerIpPerHour(),
                    HOUR))
            .flatMap(Optional::stream)
            .max(Duration::compareTo);
    if (wait.isPresent()) {
      throw ApiException.rateLimited("Too many reset requests.", wait.get());
    }

    Optional<User> user = users.findByEmail(email);
    Map<String, Object> detail = new HashMap<>();
    detail.put("email", email);
    detail.put("accountExists", user.isPresent());
    audit.record(
        AuditEvent.PASSWORD_RESET_REQUESTED,
        user.map(User::getId).orElse(null),
        detail,
        client.ip());
    user.ifPresent(this::issue);
  }

  /** Spends a token from the emailed link: new password, every session revoked. */
  @Transactional
  public void reset(String rawToken, String newPassword, ClientInfo client) {
    Optional<PasswordResetToken> found = tokens.findByTokenHash(TokenService.hash(rawToken));
    if (found.isEmpty()) {
      fail(null, "unknown", client);
      throw invalid();
    }
    PasswordResetToken token = found.get();
    Instant now = clock.instant();
    if (token.getUsedAt() != null || token.getInvalidatedAt() != null) {
      fail(token.getUserId(), token.getUsedAt() != null ? "used" : "superseded", client);
      throw invalid();
    }
    if (!token.getExpiresAt().isAfter(now)) {
      fail(token.getUserId(), "expired", client);
      throw new ApiException(
          HttpStatus.BAD_REQUEST,
          ErrorCode.RESET_TOKEN_EXPIRED,
          "This reset link has expired. Ask for a new one.");
    }
    User user = users.findById(token.getUserId()).orElseThrow(PasswordResetService::invalid);

    token.markUsed(now);
    tokens.invalidateOpenTokens(user.getId(), now);
    user.changePassword(passwordEncoder.encode(newPassword));
    // The link proves the user reads this inbox, which is all verification checks
    user.markEmailVerified(now);
    users.saveAndFlush(user);
    int revoked = sessions.revokeAllSessions(user.getId());
    audit.record(
        AuditEvent.PASSWORD_RESET, user.getId(), Map.of("sessionsRevoked", revoked), client.ip());
  }

  private void issue(User user) {
    Instant now = clock.instant();
    tokens.invalidateOpenTokens(user.getId(), now);
    String raw = newRawToken();
    PasswordResetToken token =
        tokens.save(
            new PasswordResetToken(
                user.getId(), TokenService.hash(raw), now, now.plus(properties.tokenTtl())));
    events.publishEvent(
        new PasswordResetEmailRequested(
            user.getId(), token.getId(), user.getEmail(), user.getDisplayName(), raw));
  }

  private void fail(UUID userId, String reason, ClientInfo client) {
    audit.record(AuditEvent.PASSWORD_RESET_FAILED, userId, Map.of("reason", reason), client.ip());
  }

  private String newRawToken() {
    byte[] bytes = new byte[TOKEN_BYTES];
    random.nextBytes(bytes);
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  }

  private static ApiException invalid() {
    return new ApiException(
        HttpStatus.BAD_REQUEST,
        ErrorCode.RESET_TOKEN_INVALID,
        "This reset link is not valid. It may have been used already. Ask for a new one.");
  }
}
