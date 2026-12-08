package com.group6.horizon.trade.dto;

import com.group6.horizon.market.Currency;
import com.group6.horizon.trade.Side;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

/**
 * docs/openapi.yaml TradeRequest. Give {@code quantity} (coins) or {@code amount}, not both; the
 * service checks that. {@code amount} is in {@code currency}: USD when left out, or CAD, which the
 * service converts to USD at the cached rate (G9). Never a price: trades fill at the backend's own
 * price.
 */
public record TradeRequest(
    @NotBlank(message = "Choose a coin.") String symbol,
    @NotNull(message = "Choose buy or sell.") Side side,
    @DecimalMin(value = "0", inclusive = false, message = "Quantity must be more than 0.")
        @Digits(integer = 12, fraction = 8, message = "Quantity can have at most 8 decimal places.")
        BigDecimal quantity,
    @DecimalMin(value = "0.00", inclusive = false, message = "Amount must be more than 0.00.")
        @DecimalMax(value = "1000000.00", message = "Amount can be at most 1,000,000.00.")
        @Digits(integer = 7, fraction = 2, message = "Amount can have at most 2 decimal places.")
        BigDecimal amount,
    Currency currency) {

  public TradeRequest(String symbol, Side side, BigDecimal quantity, BigDecimal amount) {
    this(symbol, side, quantity, amount, null);
  }

  public boolean enteredInCad() {
    return currency == Currency.CAD;
  }

  /** The same order with its amount in USD. */
  public TradeRequest withUsdAmount(BigDecimal usd) {
    return new TradeRequest(symbol, side, quantity, usd, Currency.USD);
  }
}
