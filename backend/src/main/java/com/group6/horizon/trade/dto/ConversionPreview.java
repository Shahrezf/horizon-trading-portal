package com.group6.horizon.trade.dto;

import java.time.Instant;

/**
 * docs/openapi.yaml ConversionPreview (F8): what a conversion would do now. Decimals as strings.
 * {@code rate} is how much of the To coin one From coin buys, before the fee.
 */
public record ConversionPreview(
    String fromSymbol,
    String toSymbol,
    String fromQuantity,
    String toQuantity,
    String fromPrice,
    String toPrice,
    String rate,
    String proceeds,
    String feePercent,
    String fee,
    String fromHoldingAfter,
    String toHoldingAfter,
    Instant priceAsOf,
    String fxRate) {}
