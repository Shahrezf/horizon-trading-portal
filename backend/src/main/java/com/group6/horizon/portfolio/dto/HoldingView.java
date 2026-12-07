package com.group6.horizon.portfolio.dto;

/** docs/openapi.yaml Holding. Decimals as strings. */
public record HoldingView(
    String symbol,
    String name,
    String quantity,
    String price,
    String value,
    String averageCost,
    String unrealizedPnl) {}
