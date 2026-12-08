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

public interface PasswordResetTokenRepository extends JpaRepository<PasswordResetToken, UUID> {

  /** Row lock: two submits of the same link run one after the other, and only one wins. */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  Optional<PasswordResetToken> findByTokenHash(String tokenHash);

  /** Every still-open token of the user stops working (a newer email, or a reset done). */
  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query(
      "update PasswordResetToken t set t.invalidatedAt = :now"
          + " where t.userId = :userId and t.usedAt is null and t.invalidatedAt is null")
  int invalidateOpenTokens(@Param("userId") UUID userId, @Param("now") Instant now);
}
