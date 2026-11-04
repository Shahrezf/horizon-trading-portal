package com.group6.horizon.market.dto;

import java.util.List;

/**
 * Current price for one coin. Decimals are strings (docs/openapi.yaml {@code Price}, {@code
 * Percent}).
 *
 * @param sparkline about 42 prices over the last 7 days, oldest first, for small trend charts
 */
public record AssetQuote(
    String symbol,
    String name,
    String price,
    String change24hPercent,
    String imageUrl,
    List<String> sparkline) {}
