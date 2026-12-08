package com.group6.horizon.trade;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;

/**
 * One coin-to-coin conversion (F8), keyed by the client's Idempotency-Key. Its two {@link Trade}
 * legs point at it. Written once and never changed: it is the receipt.
 */
@Entity
@Table(name = "conversions")
public class Conversion {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(name = "user_id", nullable = false, updatable = false)
  private UUID userId;

  @Column(name = "from_symbol", nullable = false, length = 10, updatable = false)
  private String fromSymbol;

  @Column(name = "to_symbol", nullable = false, length = 10, updatable = false)
  private String toSymbol;

  @Column(name = "from_quantity", nullable = false, precision = 28, scale = 8, updatable = false)
  private BigDecimal fromQuantity;

  @Column(name = "to_quantity", nullable = false, precision = 28, scale = 8, updatable = false)
  private BigDecimal toQuantity;

  @Column(name = "from_price", nullable = false, precision = 24, scale = 8, updatable = false)
  private BigDecimal fromPrice;

  @Column(name = "to_price", nullable = false, precision = 24, scale = 8, updatable = false)
  private BigDecimal toPrice;

  @Column(nullable = false, precision = 18, scale = 2, updatable = false)
  private BigDecimal proceeds;

  @Column(nullable = false, precision = 18, scale = 2, updatable = false)
  private BigDecimal fee;

  @Column(
      name = "from_holding_after",
      nullable = false,
      precision = 28,
      scale = 8,
      updatable = false)
  private BigDecimal fromHoldingAfter;

  @Column(name = "to_holding_after", nullable = false, precision = 28, scale = 8, updatable = false)
  private BigDecimal toHoldingAfter;

  @Column(name = "price_source", nullable = false, length = 16, updatable = false)
  private String priceSource;

  @Column(name = "price_as_of", nullable = false, updatable = false)
  private Instant priceAsOf;

  @Column(name = "idempotency_key", nullable = false, updatable = false)
  private UUID idempotencyKey;

  @Column(name = "request_hash", nullable = false, length = 64, updatable = false)
  private String requestHash;

  @CreationTimestamp
  @Column(name = "executed_at", nullable = false, updatable = false)
  private Instant executedAt;

  /** USD to CAD rate used when this was entered in CAD (G9, V11); null when entered in USD. */
  @Column(name = "fx_rate", precision = 12, scale = 6, updatable = false)
  private BigDecimal fxRate;

  protected Conversion() {}

  Conversion(
      UUID userId,
      UUID idempotencyKey,
      String requestHash,
      ConversionService.Quote quote,
      BigDecimal fromHoldingAfter,
      BigDecimal toHoldingAfter) {
    this.userId = userId;
    this.idempotencyKey = idempotencyKey;
    this.requestHash = requestHash;
    this.fromSymbol = quote.fromSymbol();
    this.toSymbol = quote.toSymbol();
    this.fromQuantity = quote.fromQuantity();
    this.toQuantity = quote.toQuantity();
    this.fromPrice = quote.fromPrice();
    this.toPrice = quote.toPrice();
    this.proceeds = quote.proceeds();
    this.fee = quote.fee();
    this.priceSource = quote.priceSource();
    this.priceAsOf = quote.priceAsOf();
    this.fromHoldingAfter = fromHoldingAfter;
    this.toHoldingAfter = toHoldingAfter;
  }

  public UUID getId() {
    return id;
  }

  public UUID getUserId() {
    return userId;
  }

  public String getFromSymbol() {
    return fromSymbol;
  }

  public String getToSymbol() {
    return toSymbol;
  }

  public BigDecimal getFromQuantity() {
    return fromQuantity;
  }

  public BigDecimal getToQuantity() {
    return toQuantity;
  }

  public BigDecimal getFromPrice() {
    return fromPrice;
  }

  public BigDecimal getToPrice() {
    return toPrice;
  }

  public BigDecimal getProceeds() {
    return proceeds;
  }

  public BigDecimal getFee() {
    return fee;
  }

  public BigDecimal getFromHoldingAfter() {
    return fromHoldingAfter;
  }

  public BigDecimal getToHoldingAfter() {
    return toHoldingAfter;
  }

  public Instant getPriceAsOf() {
    return priceAsOf;
  }

  public String getRequestHash() {
    return requestHash;
  }

  public Instant getExecutedAt() {
    return executedAt;
  }

  /** Records that the amount was typed in CAD and converted at this rate (G9). */
  void enteredInCad(BigDecimal usdToCad) {
    this.fxRate = usdToCad;
  }

  public BigDecimal getFxRate() {
    return fxRate;
  }
}
