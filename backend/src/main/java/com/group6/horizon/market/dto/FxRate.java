package com.group6.horizon.market.dto;

/**
 * docs/openapi.yaml FxRate (G9): how many CAD one USD buys, from CoinGecko and cached like the
 * prices. Used to show amounts in CAD and to convert amounts typed in CAD.
 */
public record FxRate(String base, String quote, String rate, Freshness freshness) {}
