package com.group6.horizon.trade.dto;

import java.time.Instant;

/**
 * docs/openapi.yaml TradePreview: what a trade would do now. Decimals as strings. {@code fxRate} is
 * the USD to CAD rate used when the amount was typed in CAD (G9), else null.
 */
public record TradePreview(
    String symbol,
    String side,
    String quantity,
    String price,
    String total,
    String cashAfter,
    String holdingAfter,
    Instant priceAsOf,
    String fxRate) {}
