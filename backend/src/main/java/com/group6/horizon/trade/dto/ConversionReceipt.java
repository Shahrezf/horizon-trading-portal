package com.group6.horizon.trade.dto;

import java.time.Instant;
import java.util.UUID;

/** docs/openapi.yaml ConversionReceipt (F8): a done conversion and its two trade legs. */
public record ConversionReceipt(
    UUID id,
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
    UUID sellTradeId,
    UUID buyTradeId,
    Instant executedAt,
    String fxRate) {}
