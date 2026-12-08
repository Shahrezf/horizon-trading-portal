package com.group6.horizon.trade.dto;

import java.time.Instant;
import java.util.UUID;

/** docs/openapi.yaml TradeSummary: one row of the trade history. */
public record TradeSummary(
    UUID id,
    String symbol,
    String side,
    String quantity,
    String price,
    String total,
    String fee,
    UUID conversionId,
    Instant executedAt) {}
