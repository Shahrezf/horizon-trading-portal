package com.group6.horizon.portfolio.dto;

import com.group6.horizon.market.dto.AssetQuote;
import com.group6.horizon.market.dto.Freshness;
import java.util.List;

/** docs/openapi.yaml Portfolio. The watchlist is always empty in v1 (FR-09 is v2). */
public record PortfolioResponse(
    String cashBalance,
    String holdingsValue,
    String totalValue,
    List<HoldingView> holdings,
    List<AssetQuote> watchlist,
    Freshness freshness) {}
