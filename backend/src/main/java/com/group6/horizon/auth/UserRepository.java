package com.group6.horizon.auth;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<User, UUID> {

  /** {@code email} must already be lowercased. */
  Optional<User> findByEmail(String email);

  boolean existsByEmail(String email);
}
