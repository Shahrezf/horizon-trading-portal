package com.group6.horizon.portfolio.dto;

import com.group6.horizon.market.dto.AssetQuote;
import com.group6.horizon.market.dto.Freshness;
import java.util.List;

/** docs/openapi.yaml Portfolio. {@code watchlist} holds the coins the user follows (FR-09). */
public record PortfolioResponse(
    String cashBalance,
    String holdingsValue,
    String totalValue,
    List<HoldingView> holdings,
    List<AssetQuote> watchlist,
    Freshness freshness) {}
