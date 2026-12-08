package com.group6.horizon.auth;

import com.group6.horizon.market.Currency;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

/** A Horizon account (FR-01). Email is stored lowercased; the password only as a BCrypt hash. */
@Entity
@Table(name = "users")
public class User {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(nullable = false, length = 254, unique = true)
  private String email;

  @Column(name = "password_hash", nullable = false, length = 100)
  private String passwordHash;

  @Column(name = "display_name", nullable = false, length = 50)
  private String displayName;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 16)
  private Role role = Role.TRADER;

  /** Shows amounts in USD or CAD (G9). Money is always held in USD. */
  @Enumerated(EnumType.STRING)
  @Column(name = "display_currency", nullable = false, length = 3)
  private Currency displayCurrency = Currency.USD;

  /** Null until the user finishes or skips the guided tour (G10). */
  @Column(name = "tour_seen_at")
  private Instant tourSeenAt;

  /** Null until the user opens the link in the verification email (FR-01). */
  @Column(name = "email_verified_at")
  private Instant emailVerifiedAt;

  @CreationTimestamp
  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @UpdateTimestamp
  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  protected User() {}

  public User(String email, String passwordHash, String displayName) {
    this.email = email;
    this.passwordHash = passwordHash;
    this.displayName = displayName;
  }

  public UUID getId() {
    return id;
  }

  public String getEmail() {
    return email;
  }

  public String getPasswordHash() {
    return passwordHash;
  }

  public String getDisplayName() {
    return displayName;
  }

  public Role getRole() {
    return role;
  }

  public Instant getEmailVerifiedAt() {
    return emailVerifiedAt;
  }

  public boolean isEmailVerified() {
    return emailVerifiedAt != null;
  }

  public void markEmailVerified(Instant at) {
    if (emailVerifiedAt == null) {
      emailVerifiedAt = at;
    }
  }

  public void rename(String displayName) {
    this.displayName = displayName;
  }

  public Currency getDisplayCurrency() {
    return displayCurrency;
  }

  public void showAmountsIn(Currency currency) {
    this.displayCurrency = currency;
  }

  public boolean hasSeenTour() {
    return tourSeenAt != null;
  }

  /** The first time only: a later finish keeps the original time (G10). */
  public void tourSeen(Instant at) {
    if (tourSeenAt == null) {
      tourSeenAt = at;
    }
  }

  /** Takes an already-encoded BCrypt hash, never a raw password (F4, F5). */
  public void changePassword(String passwordHash) {
    this.passwordHash = passwordHash;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public Instant getUpdatedAt() {
    return updatedAt;
  }
}
