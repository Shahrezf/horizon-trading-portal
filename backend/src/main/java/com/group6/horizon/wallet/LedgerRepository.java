package com.group6.horizon.wallet;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LedgerRepository extends JpaRepository<LedgerEntry, Long> {

  @Query("SELECT COALESCE(SUM(e.amount), 0) FROM LedgerEntry e WHERE e.userId = :userId")
  BigDecimal cashOf(@Param("userId") UUID userId);

  List<LedgerEntry> findByUserIdOrderByCreatedAtAscIdAsc(UUID userId);

  boolean existsByDepositIdAndKind(UUID depositId, LedgerEntry.Kind kind);
}
