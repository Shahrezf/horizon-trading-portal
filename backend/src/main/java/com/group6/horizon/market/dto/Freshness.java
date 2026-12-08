package com.group6.horizon.market.dto;

import java.time.Instant;

/**
 * Where a price came from and whether it can still be traded on (NFR-05, TC012, TC026).
 *
 * @param source {@code live}, {@code cache}, {@code snapshot} or {@code mock}
 * @param asOf when the data was fetched from CoinGecko (or generated, for mock)
 */
public record Freshness(boolean stale, String source, Instant asOf) {}
