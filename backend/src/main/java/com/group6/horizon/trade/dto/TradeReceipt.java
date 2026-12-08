package com.group6.horizon.trade.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * docs/openapi.yaml TradeReceipt. Decimals as strings. {@code fxRate}: the USD to CAD rate used
 * when the order was entered in CAD (G9), else null.
 */
public record TradeReceipt(
    UUID id,
    String symbol,
    String side,
    String quantity,
    String price,
    String total,
    String cashAfter,
    String holdingAfter,
    String fee,
    UUID conversionId,
    Instant executedAt,
    String fxRate) {}
