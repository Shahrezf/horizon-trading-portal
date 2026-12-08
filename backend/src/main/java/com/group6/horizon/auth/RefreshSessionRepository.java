package com.group6.horizon.auth;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RefreshSessionRepository extends JpaRepository<RefreshSession, UUID> {

  /** Row lock: two refreshes racing on the same token run one after the other. */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  Optional<RefreshSession> findByTokenHash(String tokenHash);

  List<RefreshSession> findByFamilyId(UUID familyId);

  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query(
      "update RefreshSession s set s.revokedAt = :now"
          + " where s.familyId = :familyId and s.revokedAt is null")
  int revokeFamily(@Param("familyId") UUID familyId, @Param("now") Instant now);

  /** Signs the user out everywhere: every family, every device (F4, F5). */
  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query(
      "update RefreshSession s set s.revokedAt = :now"
          + " where s.userId = :userId and s.revokedAt is null")
  int revokeAllForUser(@Param("userId") UUID userId, @Param("now") Instant now);
}
