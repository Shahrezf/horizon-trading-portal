package com.group6.horizon.trade;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ConversionRepository extends JpaRepository<Conversion, UUID> {

  Optional<Conversion> findByUserIdAndIdempotencyKey(UUID userId, UUID idempotencyKey);

  Optional<Conversion> findByIdAndUserId(UUID id, UUID userId);
}
