package com.group6.horizon.wallet;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DepositRepository extends JpaRepository<Deposit, UUID> {
  Optional<Deposit> findByUserIdAndIdempotencyKey(UUID userId, UUID idempotencyKey);

  List<Deposit> findByStatusAndAlpacaTransferIdIsNotNull(Deposit.Status status);

  boolean existsByUserIdAndStatus(UUID userId, Deposit.Status status);

  boolean existsByUserIdAndStatusIn(UUID userId, Collection<Deposit.Status> statuses);
}
