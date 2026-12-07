package com.group6.horizon.wallet;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;

/**
 * One movement of practice cash in Horizon's own ledger (FR-03). Append-only: the wallet's cash is
 * the sum of a user's entries, and a mistake is corrected with a new entry, never an edit.
 */
@Entity
@Table(name = "ledger_entries")
public class LedgerEntry {

  public enum Kind {
    DEPOSIT,
    DEPOSIT_REVERSAL,
    /** The cost of a buy (negative). */
    TRADE_BUY,
    /** The proceeds of a sell (positive). */
    TRADE_SELL
  }

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "user_id", nullable = false, updatable = false)
  private UUID userId;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 32, updatable = false)
  private Kind kind;

  /** Signed: credits are positive, debits negative. */
  @Column(nullable = false, precision = 18, scale = 2, updatable = false)
  private BigDecimal amount;

  @Column(name = "deposit_id", updatable = false)
  private UUID depositId;

  @Column(name = "trade_id", updatable = false)
  private UUID tradeId;

  @CreationTimestamp
  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  protected LedgerEntry() {}

  LedgerEntry(UUID userId, Kind kind, BigDecimal amount, UUID depositId) {
    this.userId = userId;
    this.kind = kind;
    this.amount = amount;
    this.depositId = depositId;
  }

  static LedgerEntry forTrade(UUID userId, Kind kind, BigDecimal amount, UUID tradeId) {
    LedgerEntry entry = new LedgerEntry(userId, kind, amount, null);
    entry.tradeId = tradeId;
    return entry;
  }

  public Long getId() {
    return id;
  }

  public UUID getUserId() {
    return userId;
  }

  public Kind getKind() {
    return kind;
  }

  public BigDecimal getAmount() {
    return amount;
  }

  public UUID getDepositId() {
    return depositId;
  }

  public UUID getTradeId() {
    return tradeId;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }
}
