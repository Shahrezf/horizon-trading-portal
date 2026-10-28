package com.group6.horizon.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.group6.horizon.audit.AuditLogService;
import com.group6.horizon.common.ClientInfo;
import com.group6.horizon.config.AuthProperties;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.JwtEncoder;

/** Token hashing and rotation rules, without Spring or a database. */
class TokenServiceTest {

  private static final Instant NOW = Instant.parse("2026-10-28T12:00:00Z");
  private static final ClientInfo CLIENT = new ClientInfo("127.0.0.1", "test");

  private final RefreshSessionRepository sessions = mock(RefreshSessionRepository.class);
  private final AuditLogService audit = mock(AuditLogService.class);
  private final TokenService tokens =
      new TokenService(
          mock(JwtEncoder.class),
          sessions,
          audit,
          new AuthProperties("unused", Duration.ofMinutes(15), Duration.ofDays(7)),
          Clock.fixed(NOW, ZoneOffset.UTC));

  @Test
  void hashIsLowercaseHexSha256AndNeverTheRawToken() {
    // Known SHA-256 test vector
    assertThat(TokenService.hash("abc"))
        .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    assertThat(TokenService.hash("raw-token")).matches("^[0-9a-f]{64}$").isNotEqualTo("raw-token");
  }

  @Test
  void expiredTokenIsInvalidAndNotRotated() {
    RefreshSession expired =
        new RefreshSession(
            UUID.randomUUID(),
            UUID.randomUUID(),
            TokenService.hash("old"),
            NOW.minus(Duration.ofDays(8)),
            NOW.minus(Duration.ofDays(1)),
            null,
            null);
    when(sessions.findByTokenHash(TokenService.hash("old"))).thenReturn(Optional.of(expired));

    assertThat(tokens.rotate("old", CLIENT)).isInstanceOf(TokenService.Invalid.class);
    verify(sessions, never()).save(any());
    assertThat(expired.getUsedAt()).isNull();
  }

  @Test
  void unknownOrMissingTokenIsInvalid() {
    when(sessions.findByTokenHash(any())).thenReturn(Optional.empty());

    assertThat(tokens.rotate("nope", CLIENT)).isInstanceOf(TokenService.Invalid.class);
    assertThat(tokens.rotate(null, CLIENT)).isInstanceOf(TokenService.Invalid.class);
    assertThat(tokens.rotate(" ", CLIENT)).isInstanceOf(TokenService.Invalid.class);
  }
}
