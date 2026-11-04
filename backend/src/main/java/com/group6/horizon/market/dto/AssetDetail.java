package com.group6.horizon.market.dto;

import java.util.List;

/** {@link AssetQuote} plus 24h market stats (TC011). */
public record AssetDetail(
    String symbol,
    String name,
    String price,
    String change24hPercent,
    String imageUrl,
    List<String> sparkline,
    String marketCap,
    String volume24h,
    String high24h,
    String low24h,
    Freshness freshness) {}
