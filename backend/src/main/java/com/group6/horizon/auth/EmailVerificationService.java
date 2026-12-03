package com.group6.horizon.auth;

import com.group6.horizon.audit.AuditEvent;
import com.group6.horizon.audit.AuditLogService;
import com.group6.horizon.common.ApiException;
import com.group6.horizon.common.ClientInfo;
import com.group6.horizon.common.ErrorCode;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Email verification at sign-up (FR-01). Tokens are 32 random bytes; only their SHA-256 digest is
 * stored, like refresh tokens (NFR-03). The email itself goes out after the transaction commits
 * ({@link VerificationMailer}), so a slow or failing mail provider never undoes a registration.
 */
@Service
@EnableConfigurationProperties(EmailVerificationProperties.class)
public class EmailVerificationService {

  /** Published inside the transaction; {@link VerificationMailer} sends it after commit. */
  public record VerificationEmailRequested(
      UUID userId, UUID tokenId, String email, String displayName, String rawToken) {}

  private static final int TOKEN_BYTES = 32;
  private static final Duration RATE_WINDOW = Duration.ofDays(1);

  private final EmailVerificationTokenRepository tokens;
  private final UserRepository users;
  private final AuditLogService audit;
  private final ApplicationEventPublisher events;
  private final EmailVerificationProperties properties;
  private final Clock clock;
  private final SecureRandom random = new SecureRandom();

  public EmailVerificationService(
      EmailVerificationTokenRepository tokens,
      UserRepository users,
      AuditLogService audit,
      ApplicationEventPublisher events,
      EmailVerificationProperties properties,
      Clock clock) {
    this.tokens = tokens;
    this.users = users;
    this.audit = audit;
    this.events = events;
    this.properties = properties;
    this.clock = clock;
  }

  /** Registration: a first token and email. Joins the caller's transaction. */
  @Transactional
  public void sendFirst(User user) {
    issue(user);
  }

  /** "Resend email" for the signed-in user. Limited per user (cooldown and a daily cap). */
  @Transactional
  public void resend(UUID userId) {
    User user =
        users
            .findById(userId)
            .orElseThrow(
                () ->
                    new ApiException(
                        HttpStatus.UNAUTHORIZED,
                        ErrorCode.UNAUTHENTICATED,
                        "Please log in to continue."));
    if (user.isEmailVerified()) {
      throw new ApiException(
          HttpStatus.CONFLICT, ErrorCode.EMAIL_ALREADY_VERIFIED, "Your email is already verified.");
    }

    Instant now = clock.instant();
    Optional<EmailVerificationToken> latest = tokens.findFirstByUserIdOrderByCreatedAtDesc(userId);
    if (latest.isPresent()) {
      Instant allowedAt = latest.get().getCreatedAt().plus(properties.resendCooldown());
      if (allowedAt.isAfter(now)) {
        throw rateLimited(Duration.between(now, allowedAt));
      }
    }
    if (tokens.countByUserIdAndCreatedAtAfter(userId, now.minus(RATE_WINDOW))
        >= properties.maxSendsPerDay()) {
      throw rateLimited(RATE_WINDOW);
    }
    issue(user);
  }

  /**
   * Spends a token from the emailed link. Opening an old link again after the account is verified
   * is a success, so a double click or a mail scanner cannot show the user an error.
   */
  @Transactional
  public void verify(String rawToken, ClientInfo client) {
    if (rawToken == null || rawToken.isBlank()) {
      throw invalid();
    }
    Optional<EmailVerificationToken> found = tokens.findByTokenHash(TokenService.hash(rawToken));
    if (found.isEmpty()) {
      fail(null, "unknown", client);
      throw invalid();
    }
    EmailVerificationToken token = found.get();
    User user = users.findById(token.getUserId()).orElseThrow(EmailVerificationService::invalid);
    Instant now = clock.instant();

    if (token.getUsedAt() != null || token.getInvalidatedAt() != null) {
      if (user.isEmailVerified()) {
        return;
      }
      fail(user.getId(), "superseded", client);
      throw invalid();
    }
    if (!token.getExpiresAt().isAfter(now)) {
      fail(user.getId(), "expired", client);
      throw new ApiException(
          HttpStatus.BAD_REQUEST,
          ErrorCode.VERIFICATION_TOKEN_EXPIRED,
          "This verification link has expired. Sign in and request a new one.");
    }

    token.markUsed(now);
    user.markEmailVerified(now);
    users.saveAndFlush(user);
    tokens.invalidateOpenTokens(user.getId(), now);
    audit.record(AuditEvent.EMAIL_VERIFIED, user.getId(), Map.of(), client.ip());
  }

  private void issue(User user) {
    Instant now = clock.instant();
    tokens.invalidateOpenTokens(user.getId(), now);
    String raw = newRawToken();
    EmailVerificationToken token =
        tokens.save(
            new EmailVerificationToken(
                user.getId(), TokenService.hash(raw), now, now.plus(properties.tokenTtl())));
    events.publishEvent(
        new VerificationEmailRequested(
            user.getId(), token.getId(), user.getEmail(), user.getDisplayName(), raw));
  }

  private void fail(UUID userId, String reason, ClientInfo client) {
    audit.record(
        AuditEvent.EMAIL_VERIFICATION_FAILED, userId, Map.of("reason", reason), client.ip());
  }

  private String newRawToken() {
    byte[] bytes = new byte[TOKEN_BYTES];
    random.nextBytes(bytes);
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  }

  private static ApiException invalid() {
    return new ApiException(
        HttpStatus.BAD_REQUEST,
        ErrorCode.VERIFICATION_TOKEN_INVALID,
        "This verification link is not valid. Use the newest email we sent, or request a new one.");
  }

  private static ApiException rateLimited(Duration wait) {
    long seconds = Math.max(1, wait.toSeconds());
    return new ApiException(
        HttpStatus.TOO_MANY_REQUESTS,
        ErrorCode.RATE_LIMITED,
        "Please wait before requesting another email.",
        seconds);
  }
}
