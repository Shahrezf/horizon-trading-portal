package com.group6.horizon.trade;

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
 * One filled practice trade, keyed by the client's Idempotency-Key (FR-06, FR-08, TC025). Written
 * once and never changed: it is the receipt, so a replay returns exactly what the user first saw.
 *
 * <p>A conversion leg (F8) has no key of its own: its {@link Conversion} holds it, and the BUY leg
 * carries the conversion fee, which is included in its total.
 */
@Entity
@Table(name = "trades")
public class Trade {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(name = "user_id", nullable = false, updatable = false)
  private UUID userId;

  @Column(nullable = false, length = 10, updatable = false)
  private String symbol;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 4, updatable = false)
  private Side side;

  @Column(nullable = false, precision = 28, scale = 8, updatable = false)
  private BigDecimal quantity;

  @Column(nullable = false, precision = 24, scale = 8, updatable = false)
  private BigDecimal price;

  @Column(nullable = false, precision = 18, scale = 2, updatable = false)
  private BigDecimal total;

  @Column(name = "cash_after", nullable = false, precision = 18, scale = 2, updatable = false)
  private BigDecimal cashAfter;

  @Column(name = "holding_after", nullable = false, precision = 28, scale = 8, updatable = false)
  private BigDecimal holdingAfter;

  @Column(name = "price_source", nullable = false, length = 16, updatable = false)
  private String priceSource;

  @Column(name = "price_as_of", nullable = false, updatable = false)
  private Instant priceAsOf;

  @Column(name = "idempotency_key", updatable = false)
  private UUID idempotencyKey;

  @Column(name = "request_hash", length = 64, updatable = false)
  private String requestHash;

  @Column(name = "conversion_id", updatable = false)
  private UUID conversionId;

  @Column(nullable = false, precision = 18, scale = 2, updatable = false)
  private BigDecimal fee = BigDecimal.ZERO;

  @CreationTimestamp
  @Column(name = "executed_at", nullable = false, updatable = false)
  private Instant executedAt;

  /** USD to CAD rate used when this was entered in CAD (G9, V11); null when entered in USD. */
  @Column(name = "fx_rate", precision = 12, scale = 6, updatable = false)
  private BigDecimal fxRate;

  protected Trade() {}

  Trade(
      UUID userId,
      UUID idempotencyKey,
      String requestHash,
      TradeService.Fill fill,
      BigDecimal cashAfter,
      BigDecimal holdingAfter) {
    this.userId = userId;
    this.idempotencyKey = idempotencyKey;
    this.requestHash = requestHash;
    this.symbol = fill.symbol();
    this.side = fill.side();
    this.quantity = fill.quantity();
    this.price = fill.price();
    this.total = fill.total();
    this.priceSource = fill.priceSource();
    this.priceAsOf = fill.priceAsOf();
    this.cashAfter = cashAfter;
    this.holdingAfter = holdingAfter;
  }

  /** One leg of a conversion (F8): no key of its own, cash unchanged. */
  static Trade conversionLeg(
      UUID userId,
      UUID conversionId,
      TradeService.Fill fill,
      BigDecimal fee,
      BigDecimal cash,
      BigDecimal holdingAfter) {
    Trade t = new Trade(userId, null, null, fill, cash, holdingAfter);
    t.conversionId = conversionId;
    t.fee = fee;
    return t;
  }

  public UUID getConversionId() {
    return conversionId;
  }

  public BigDecimal getFee() {
    return fee;
  }

  public UUID getId() {
    return id;
  }

  public UUID getUserId() {
    return userId;
  }

  public String getSymbol() {
    return symbol;
  }

  public Side getSide() {
    return side;
  }

  public BigDecimal getQuantity() {
    return quantity;
  }

  public BigDecimal getPrice() {
    return price;
  }

  public BigDecimal getTotal() {
    return total;
  }

  public BigDecimal getCashAfter() {
    return cashAfter;
  }

  public BigDecimal getHoldingAfter() {
    return holdingAfter;
  }

  public String getPriceSource() {
    return priceSource;
  }

  public Instant getPriceAsOf() {
    return priceAsOf;
  }

  public UUID getIdempotencyKey() {
    return idempotencyKey;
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
