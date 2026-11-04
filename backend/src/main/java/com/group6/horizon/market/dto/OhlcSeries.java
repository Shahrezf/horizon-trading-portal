package com.group6.horizon.market.dto;

import java.util.List;

/** Candles for one coin and range, oldest first. */
public record OhlcSeries(String symbol, int days, List<Candle> candles, Freshness freshness) {}
