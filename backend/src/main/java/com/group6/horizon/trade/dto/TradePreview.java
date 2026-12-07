package com.group6.horizon.trade.dto;

import java.time.Instant;

/** docs/openapi.yaml TradePreview: what a trade would do now. Decimals as strings. */
public record TradePreview(
    String symbol,
    String side,
    String quantity,
    String price,
    String total,
    String cashAfter,
    String holdingAfter,
    Instant priceAsOf) {}
