package com.group6.horizon.auth;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EmailVerificationTokenRepository
    extends JpaRepository<EmailVerificationToken, UUID> {

  /** Row lock: two clicks on the same link run one after the other. */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  Optional<EmailVerificationToken> findByTokenHash(String tokenHash);

  Optional<EmailVerificationToken> findFirstByUserIdOrderByCreatedAtDesc(UUID userId);

  long countByUserIdAndCreatedAtAfter(UUID userId, Instant since);

  /** Every still-open token of the user stops working (a newer email, or verification done). */
  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query(
      "update EmailVerificationToken t set t.invalidatedAt = :now"
          + " where t.userId = :userId and t.usedAt is null and t.invalidatedAt is null")
  int invalidateOpenTokens(@Param("userId") UUID userId, @Param("now") Instant now);
}
