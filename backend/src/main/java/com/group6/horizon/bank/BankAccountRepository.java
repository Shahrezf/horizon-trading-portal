package com.group6.horizon.bank;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BankAccountRepository extends JpaRepository<BankAccount, UUID> {
  Optional<BankAccount> findByUserId(UUID userId);

  List<BankAccount> findByStatus(BankAccount.Status status);

  boolean existsByUserIdAndStatus(UUID userId, BankAccount.Status status);
}
