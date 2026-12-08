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
import org.hibernate.annotations.UpdateTimestamp;

/**
 * One wallet funding, keyed by the client's Idempotency-Key (FR-03, TC008). {@code status} is what
 * the user sees: COMPLETED once the money is credited to Horizon's ledger. {@code settlement} is
 * the Alpaca ACH transfer behind it, which clears in the background.
 */
@Entity
@Table(name = "deposits")
public class Deposit {

  public enum Status {
    PENDING,
    COMPLETED,
    FAILED
  }

  /** The Alpaca side of a credited deposit. */
  public enum Settlement {
    /** Credited; the ACH transfer is not created yet (e.g. the ACH link is not approved). */
    WAITING,
    /** The ACH transfer exists and is clearing. */
    SENT,
    /** Alpaca received the money. */
    SETTLED,
    /** Alpaca refused it; the credit was reversed. */
    REJECTED
  }

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(name = "user_id", nullable = false, updatable = false)
  private UUID userId;

  @Column(name = "bank_account_id", nullable = false, updatable = false)
  private UUID bankAccountId;

  @Column(nullable = false, precision = 18, scale = 2, updatable = false)
  private BigDecimal amount;

  @Column(name = "idempotency_key", nullable = false, updatable = false)
  private UUID idempotencyKey;

  @Column(name = "request_hash", nullable = false, length = 64, updatable = false)
  private String requestHash;

  @Column(name = "unit_payment_id")
  private String unitPaymentId;

  @Column(name = "alpaca_transfer_id")
  private String alpacaTransferId;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 16)
  private Status status = Status.PENDING;

  @Enumerated(EnumType.STRING)
  @Column(length = 16)
  private Settlement settlement;

  @Column(name = "cash_balance_after", precision = 18, scale = 2)
  private BigDecimal cashBalanceAfter;

  @Column(name = "error_code")
  private String errorCode;

  @CreationTimestamp
  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @UpdateTimestamp
  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  /** USD to CAD rate used when this was entered in CAD (G9, V11); null when entered in USD. */
  @Column(name = "fx_rate", precision = 12, scale = 6, updatable = false)
  private BigDecimal fxRate;

  protected Deposit() {}

  Deposit(
      UUID userId, UUID bankAccountId, BigDecimal amount, UUID idempotencyKey, String requestHash) {
    this.userId = userId;
    this.bankAccountId = bankAccountId;
    this.amount = amount;
    this.idempotencyKey = idempotencyKey;
    this.requestHash = requestHash;
  }

  void unitPaid(String paymentId) {
    this.unitPaymentId = paymentId;
  }

  /** The money is in the user's ledger; Alpaca settles later. */
  void credited(BigDecimal cashBalance) {
    this.status = Status.COMPLETED;
    this.settlement = Settlement.WAITING;
    this.cashBalanceAfter = cashBalance;
    this.errorCode = null;
  }

  void sent(String transferId) {
    this.alpacaTransferId = transferId;
    this.settlement = Settlement.SENT;
  }

  void settled() {
    this.settlement = Settlement.SETTLED;
  }

  /** Alpaca refused the transfer, so the credit has been reversed. */
  void rejected(String code) {
    this.status = Status.FAILED;
    this.settlement = Settlement.REJECTED;
    this.errorCode = code;
  }

  void failed(String code) {
    this.status = Status.FAILED;
    this.errorCode = code;
  }

  public UUID getId() {
    return id;
  }

  public UUID getUserId() {
    return userId;
  }

  public UUID getBankAccountId() {
    return bankAccountId;
  }

  public BigDecimal getAmount() {
    return amount;
  }

  public UUID getIdempotencyKey() {
    return idempotencyKey;
  }

  public String getRequestHash() {
    return requestHash;
  }

  public String getUnitPaymentId() {
    return unitPaymentId;
  }

  public String getAlpacaTransferId() {
    return alpacaTransferId;
  }

  public Status getStatus() {
    return status;
  }

  public Settlement getSettlement() {
    return settlement;
  }

  public BigDecimal getCashBalanceAfter() {
    return cashBalanceAfter;
  }

  public String getErrorCode() {
    return errorCode;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  /** Records that the amount was typed in CAD and converted at this rate (G9). */
  void enteredInCad(BigDecimal usdToCad) {
    this.fxRate = usdToCad;
  }

  public BigDecimal getFxRate() {
    return fxRate;
  }
}
