package com.group6.horizon.trade;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.UpdateTimestamp;

/**
 * A user's position in one coin (FR-04, FR-06). Changed only by the trade engine under the user's
 * row lock; a position sold down to zero is deleted.
 */
@Entity
@Table(name = "holdings")
public class Holding {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(name = "user_id", nullable = false, updatable = false)
  private UUID userId;

  @Column(nullable = false, length = 10, updatable = false)
  private String symbol;

  @Column(nullable = false, precision = 28, scale = 8)
  private BigDecimal quantity;

  /** Average buy price per coin: cash paid divided by coins bought. A sell leaves it as is. */
  @Column(name = "average_cost", nullable = false, precision = 24, scale = 8)
  private BigDecimal averageCost;

  @UpdateTimestamp
  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  protected Holding() {}

  Holding(UUID userId, String symbol) {
    this.userId = userId;
    this.symbol = symbol;
    this.quantity = BigDecimal.ZERO;
    this.averageCost = BigDecimal.ZERO;
  }

  void bought(BigDecimal coins, BigDecimal cost) {
    BigDecimal newQuantity = quantity.add(coins);
    averageCost =
        quantity.multiply(averageCost).add(cost).divide(newQuantity, 8, RoundingMode.HALF_UP);
    quantity = newQuantity;
  }

  void sold(BigDecimal coins) {
    quantity = quantity.subtract(coins);
  }

  public UUID getUserId() {
    return userId;
  }

  public String getSymbol() {
    return symbol;
  }

  public BigDecimal getQuantity() {
    return quantity;
  }

  public BigDecimal getAverageCost() {
    return averageCost;
  }
}
