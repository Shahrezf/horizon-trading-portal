package com.group6.horizon.bank;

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

/**
 * The user's Unit sandbox checking account and the state of the whole link (FR-02). Only the last 4
 * digits of the account number are kept (NFR-04).
 */
@Entity
@Table(name = "bank_accounts")
public class BankAccount {

  public enum Status {
    PENDING,
    ACTIVE,
    FAILED
  }

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(name = "user_id", nullable = false, unique = true, updatable = false)
  private UUID userId;

  @Column(name = "unit_application_id")
  private String unitApplicationId;

  @Column(name = "unit_customer_id")
  private String unitCustomerId;

  @Column(name = "unit_account_id")
  private String unitAccountId;

  @Column(name = "routing_number", length = 9)
  private String routingNumber;

  @Column(name = "account_mask", length = 4)
  private String accountMask;

  @Column(name = "starting_balance_at")
  private Instant startingBalanceAt;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 16)
  private Status status = Status.PENDING;

  @CreationTimestamp
  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @UpdateTimestamp
  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  protected BankAccount() {}

  public BankAccount(UUID userId) {
    this.userId = userId;
  }

  void applicationSubmitted(UnitClient.Application application) {
    this.unitApplicationId = application.id();
    if (application.customerId() != null) {
      this.unitCustomerId = application.customerId();
    }
  }

  void accountOpened(UnitClient.DepositAccount account) {
    this.unitAccountId = account.id();
    this.routingNumber = account.routingNumber();
    this.accountMask = account.mask();
  }

  void startingBalancePaid() {
    this.startingBalanceAt = Instant.now();
  }

  void setStatus(Status status) {
    this.status = status;
  }

  public boolean active() {
    return status == Status.ACTIVE;
  }

  public UUID getId() {
    return id;
  }

  public UUID getUserId() {
    return userId;
  }

  public String getUnitApplicationId() {
    return unitApplicationId;
  }

  public String getUnitCustomerId() {
    return unitCustomerId;
  }

  public String getUnitAccountId() {
    return unitAccountId;
  }

  public String getRoutingNumber() {
    return routingNumber;
  }

  public String getAccountMask() {
    return accountMask;
  }

  public Instant getStartingBalanceAt() {
    return startingBalanceAt;
  }

  public Status getStatus() {
    return status;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }
}
