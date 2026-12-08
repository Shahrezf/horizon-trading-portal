package com.group6.horizon.trade;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TradeRepository extends JpaRepository<Trade, UUID> {

  Optional<Trade> findByUserIdAndIdempotencyKey(UUID userId, UUID idempotencyKey);

  List<Trade> findByUserIdOrderByExecutedAtAscIdAsc(UUID userId);

  Optional<Trade> findByIdAndUserId(UUID id, UUID userId);

  List<Trade> findByConversionIdOrderBySideDesc(UUID conversionId);

  Page<Trade> findByUserIdOrderByExecutedAtDescIdDesc(UUID userId, Pageable pageable);

  /**
   * Locks the user's row until the transaction ends (TC024). Every trade takes this lock first, so
   * one user's orders run one at a time: the cash and holding each one checks cannot change under
   * it. A database lock, so it holds across backend instances too.
   */
  @Query(value = "SELECT id FROM users WHERE id = :userId FOR UPDATE", nativeQuery = true)
  Optional<UUID> lockUser(@Param("userId") UUID userId);
}
