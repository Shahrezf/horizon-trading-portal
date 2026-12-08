package com.group6.horizon.market.dto;

import java.util.List;

/** Prices for one coin over the last {@code days}, oldest first, about every 5 minutes (F7). */
public record PriceSeries(String symbol, int days, List<PricePoint> points, Freshness freshness) {}
