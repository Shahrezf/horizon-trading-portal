package com.group6.horizon.trade.dto;

import com.group6.horizon.market.Currency;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import java.math.BigDecimal;

/**
 * docs/openapi.yaml ConversionRequest (F8). Give {@code quantity} (coins of the From coin) or
 * {@code amount} (their value), not both; the service checks that. {@code amount} is in {@code
 * currency}: USD when left out, or CAD, converted to USD at the cached rate (G9). Never a price.
 */
public record ConversionRequest(
    @NotBlank(message = "Choose the coin to convert from.") String fromSymbol,
    @NotBlank(message = "Choose the coin to convert to.") String toSymbol,
    @DecimalMin(value = "0", inclusive = false, message = "Quantity must be more than 0.")
        @Digits(integer = 12, fraction = 8, message = "Quantity can have at most 8 decimal places.")
        BigDecimal quantity,
    @DecimalMin(value = "0.00", inclusive = false, message = "Amount must be more than 0.00.")
        @DecimalMax(value = "1000000.00", message = "Amount can be at most 1,000,000.00.")
        @Digits(integer = 7, fraction = 2, message = "Amount can have at most 2 decimal places.")
        BigDecimal amount,
    Currency currency) {

  public ConversionRequest(
      String fromSymbol, String toSymbol, BigDecimal quantity, BigDecimal amount) {
    this(fromSymbol, toSymbol, quantity, amount, null);
  }

  public boolean enteredInCad() {
    return currency == Currency.CAD;
  }

  /** The same conversion with its amount in USD. */
  public ConversionRequest withUsdAmount(BigDecimal usd) {
    return new ConversionRequest(fromSymbol, toSymbol, quantity, usd, Currency.USD);
  }
}
