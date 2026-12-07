package com.group6.horizon.wallet.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.UUID;

/** docs/openapi.yaml DepositRequest. The amount arrives as a decimal string (TC009). */
public record DepositRequest(
    @NotNull(message = "Choose the bank account to fund from.") UUID linkedAccountId,
    @NotNull(message = "Amount is required.")
        @DecimalMin(value = "0.00", inclusive = false, message = "Amount must be more than 0.00.")
        @DecimalMax(value = "1000000.00", message = "Amount can be at most 1,000,000.00.")
        @Digits(integer = 7, fraction = 2, message = "Amount can have at most 2 decimal places.")
        BigDecimal amount) {}
