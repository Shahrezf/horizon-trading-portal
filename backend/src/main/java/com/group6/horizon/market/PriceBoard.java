package com.group6.horizon.market;

import com.group6.horizon.market.dto.Freshness;
import java.math.BigDecimal;
import java.util.Map;

/** Current server-side prices for every listed coin, with their shared freshness. */
public record PriceBoard(Map<TrackedAsset, BigDecimal> prices, Freshness freshness) {}
