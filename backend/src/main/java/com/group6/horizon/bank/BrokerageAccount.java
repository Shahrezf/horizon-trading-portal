package com.group6.horizon.bank;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

/** The user's Alpaca sandbox brokerage account: their practice wallet (FR-02, FR-03). */
@Entity
@Table(name = "brokerage_accounts")
public class BrokerageAccount {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(name = "user_id", nullable = false, unique = true, updatable = false)
  private UUID userId;

  @Column(name = "alpaca_account_id", nullable = false, unique = true, updatable = false)
  private String alpacaAccountId;

  @Column(name = "alpaca_account_number")
  private String alpacaAccountNumber;

  @Column(name = "alpaca_ach_relationship_id")
  private String achRelationshipId;

  @Column(name = "ach_relationship_status")
  private String achRelationshipStatus;

  @Column(nullable = false)
  private String status;

  @Column(name = "crypto_status")
  private String cryptoStatus;

  @CreationTimestamp
  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @UpdateTimestamp
  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  protected BrokerageAccount() {}

  public BrokerageAccount(UUID userId, AlpacaClient.Account account) {
    this.userId = userId;
    this.alpacaAccountId = account.id();
    update(account);
  }

  public void update(AlpacaClient.Account account) {
    this.alpacaAccountNumber = account.accountNumber();
    this.status = account.status();
    this.cryptoStatus = account.cryptoStatus();
  }

  public void linkAch(AlpacaClient.AchRelationship relationship) {
    this.achRelationshipId = relationship.id();
    this.achRelationshipStatus = relationship.status();
  }

  /**
   * Open for ACH linking and deposits. Crypto status is kept but does not gate this: the sandbox
   * left it at APPROVED on an ACTIVE account (Dec 6). Trading (T13) decides which crypto statuses
   * it accepts.
   */
  public boolean active() {
    return "ACTIVE".equals(status);
  }

  public boolean achApproved() {
    return "APPROVED".equals(achRelationshipStatus);
  }

  public UUID getId() {
    return id;
  }

  public UUID getUserId() {
    return userId;
  }

  public String getAlpacaAccountId() {
    return alpacaAccountId;
  }

  public String getAlpacaAccountNumber() {
    return alpacaAccountNumber;
  }

  public String getAchRelationshipId() {
    return achRelationshipId;
  }

  public String getStatus() {
    return status;
  }

  public String getCryptoStatus() {
    return cryptoStatus;
  }
}
