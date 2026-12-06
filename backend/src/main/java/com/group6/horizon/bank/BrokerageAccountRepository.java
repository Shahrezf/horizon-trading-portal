package com.group6.horizon.bank;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BrokerageAccountRepository extends JpaRepository<BrokerageAccount, UUID> {
  Optional<BrokerageAccount> findByUserId(UUID userId);
}
