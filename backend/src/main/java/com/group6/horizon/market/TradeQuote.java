package com.group6.horizon.market;

import com.group6.horizon.market.dto.Freshness;
import java.math.BigDecimal;

/** A coin's current server-side price, for filling a trade. Never from the client. */
public record TradeQuote(TrackedAsset asset, BigDecimal price, Freshness freshness) {}
