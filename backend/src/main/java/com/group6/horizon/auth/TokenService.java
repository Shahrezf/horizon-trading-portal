package com.group6.horizon.auth;

import com.group6.horizon.audit.AuditEvent;
import com.group6.horizon.audit.AuditLogService;
import com.group6.horizon.common.ClientInfo;
import com.group6.horizon.config.AuthProperties;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Access JWTs and refresh-token rotation with reuse detection (NFR-03, TC005). Refresh tokens are
 * 32 random bytes; only their SHA-256 hex digest is stored.
 */
@Service
public class TokenService {

  public static final String ROLE_CLAIM = "role";
  private static final int REFRESH_TOKEN_BYTES = 32;

  /** Outcome of {@link #rotate}. Returned, not thrown, so a reuse revocation commits. */
  public sealed interface RotationResult permits Rotated, Reused, Invalid {}

  public record Rotated(UUID userId, String refreshToken) implements RotationResult {}

  public record Reused(UUID userId) implements RotationResult {}

  public record Invalid() implements RotationResult {}

  private final JwtEncoder jwtEncoder;
  private final RefreshSessionRepository sessions;
  private final AuditLogService audit;
  private final AuthProperties properties;
  private final Clock clock;
  private final SecureRandom random = new SecureRandom();

  public TokenService(
      JwtEncoder jwtEncoder,
      RefreshSessionRepository sessions,
      AuditLogService audit,
      AuthProperties properties,
      Clock clock) {
    this.jwtEncoder = jwtEncoder;
    this.sessions = sessions;
    this.audit = audit;
    this.properties = properties;
    this.clock = clock;
  }

  public String issueAccessToken(User user) {
    Instant now = clock.instant();
    JwtClaimsSet claims =
        JwtClaimsSet.builder()
            .subject(user.getId().toString())
            .claim(ROLE_CLAIM, user.getRole().name())
            .issuedAt(now)
            .expiresAt(now.plus(properties.accessTtl()))
            .build();
    JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
    return jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
  }

  /** Login or register: a new family. Returns the raw token for the cookie. */
  @Transactional
  public String startSession(UUID userId, ClientInfo client) {
    String raw = newRawToken();
    sessions.save(newSession(userId, UUID.randomUUID(), raw, client));
    return raw;
  }

  /**
   * Spends {@code rawToken} and issues its successor in the same family. A token that was already
   * used or revoked revokes the whole family and is audited.
   */
  @Transactional
  public RotationResult rotate(String rawToken, ClientInfo client) {
    if (rawToken == null || rawToken.isBlank()) {
      return new Invalid();
    }
    Optional<RefreshSession> found = sessions.findByTokenHash(hash(rawToken));
    if (found.isEmpty()) {
      return new Invalid();
    }
    RefreshSession current = found.get();
    Instant now = clock.instant();

    if (current.getUsedAt() != null || current.getRevokedAt() != null) {
      sessions.revokeFamily(current.getFamilyId(), now);
      audit.record(
          AuditEvent.REFRESH_REUSE,
          current.getUserId(),
          Map.of("familyId", current.getFamilyId().toString()),
          client.ip());
      return new Reused(current.getUserId());
    }
    if (!current.getExpiresAt().isAfter(now)) {
      return new Invalid();
    }

    String raw = newRawToken();
    RefreshSession next =
        sessions.save(newSession(current.getUserId(), current.getFamilyId(), raw, client));
    current.markUsed(now, next.getId());
    return new Rotated(current.getUserId(), raw);
  }

  /** Logout: revokes the token's family. Returns the user it belonged to, if any. */
  @Transactional
  public Optional<UUID> revokeSession(String rawToken) {
    if (rawToken == null || rawToken.isBlank()) {
      return Optional.empty();
    }
    return sessions
        .findByTokenHash(hash(rawToken))
        .map(
            session -> {
              sessions.revokeFamily(session.getFamilyId(), clock.instant());
              return session.getUserId();
            });
  }

  /**
   * Revokes every refresh family of the user. Access tokens already issued stay valid until they
   * expire (at most {@code app.auth.access-ttl}). Returns how many rows were revoked.
   */
  @Transactional
  public int revokeAllSessions(UUID userId) {
    return sessions.revokeAllForUser(userId, clock.instant());
  }

  /** Lowercase hex SHA-256, matching the {@code refresh_sessions.token_hash} check. */
  public static String hash(String rawToken) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      return HexFormat.of().formatHex(digest.digest(rawToken.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256 is required by every JVM", e);
    }
  }

  private RefreshSession newSession(UUID userId, UUID familyId, String raw, ClientInfo client) {
    Instant now = clock.instant();
    return new RefreshSession(
        userId,
        familyId,
        hash(raw),
        now,
        now.plus(properties.refreshTtl()),
        client.userAgent(),
        client.ip());
  }

  private String newRawToken() {
    byte[] bytes = new byte[REFRESH_TOKEN_BYTES];
    random.nextBytes(bytes);
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  }
}
