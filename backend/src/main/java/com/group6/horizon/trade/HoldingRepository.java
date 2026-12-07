package com.group6.horizon.trade;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface HoldingRepository extends JpaRepository<Holding, UUID> {

  Optional<Holding> findByUserIdAndSymbol(UUID userId, String symbol);

  List<Holding> findByUserIdOrderBySymbol(UUID userId);

  /** The holding row, locked FOR UPDATE until the trade's transaction ends (TC024). */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("SELECT h FROM Holding h WHERE h.userId = :userId AND h.symbol = :symbol")
  Optional<Holding> lockByUserIdAndSymbol(
      @Param("userId") UUID userId, @Param("symbol") String symbol);
}
