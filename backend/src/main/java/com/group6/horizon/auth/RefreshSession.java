package com.group6.horizon.auth;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/**
 * One issued refresh token (NFR-03). Only the SHA-256 hex digest is stored. Every rotation adds a
 * row to the same {@code familyId}; presenting a used or revoked token revokes the whole family.
 */
@Entity
@Table(name = "refresh_sessions")
public class RefreshSession {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(name = "user_id", nullable = false)
  private UUID userId;

  @Column(name = "family_id", nullable = false)
  private UUID familyId;

  @Column(name = "token_hash", nullable = false, length = 64, unique = true)
  private String tokenHash;

  @Column(name = "expires_at", nullable = false)
  private Instant expiresAt;

  @Column(name = "used_at")
  private Instant usedAt;

  @Column(name = "revoked_at")
  private Instant revokedAt;

  @Column(name = "replaced_by")
  private UUID replacedBy;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @Column(name = "user_agent", length = 512)
  private String userAgent;

  @Column(length = 45)
  private String ip;

  protected RefreshSession() {}

  public RefreshSession(
      UUID userId,
      UUID familyId,
      String tokenHash,
      Instant createdAt,
      Instant expiresAt,
      String userAgent,
      String ip) {
    this.userId = userId;
    this.familyId = familyId;
    this.tokenHash = tokenHash;
    this.createdAt = createdAt;
    this.expiresAt = expiresAt;
    this.userAgent = userAgent;
    this.ip = ip;
  }

  /** Rotation: this token is spent and {@code successor} replaces it. */
  public void markUsed(Instant at, UUID successor) {
    this.usedAt = at;
    this.replacedBy = successor;
  }

  public UUID getId() {
    return id;
  }

  public UUID getUserId() {
    return userId;
  }

  public UUID getFamilyId() {
    return familyId;
  }

  public String getTokenHash() {
    return tokenHash;
  }

  public Instant getExpiresAt() {
    return expiresAt;
  }

  public Instant getUsedAt() {
    return usedAt;
  }

  public Instant getRevokedAt() {
    return revokedAt;
  }

  public UUID getReplacedBy() {
    return replacedBy;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }
}
