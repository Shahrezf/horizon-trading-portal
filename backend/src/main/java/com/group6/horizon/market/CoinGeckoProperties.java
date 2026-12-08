package com.group6.horizon.market;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * {@code app.coingecko.*} (FR-05, NFR-05). The API key is optional: without it CoinGecko's public
 * tier is used, which is rate limited harder. Demo keys use the {@code x-cg-demo-api-key} header,
 * Pro keys {@code x-cg-pro-api-key} with the pro base URL.
 *
 * @param marketsTtl how long one batched prices call is reused before CoinGecko is asked again
 * @param ohlcTtl how long candles for one coin and range are reused
 * @param seriesTtl how long the 5-minute price series for one coin is reused (F7)
 * @param staleAfter prices older than this are flagged stale and trading is refused (TC012)
 * @param retryAfterFailure after a failed call, wait this long before trying CoinGecko again
 */
@Validated
@ConfigurationProperties(prefix = "app.coingecko")
public record CoinGeckoProperties(
    @NotBlank String baseUrl,
    String apiKey,
    @DefaultValue("x-cg-demo-api-key") String apiKeyHeader,
    @DefaultValue("2m") @NotNull Duration marketsTtl,
    @DefaultValue("10m") @NotNull Duration ohlcTtl,
    @DefaultValue("3m") @NotNull Duration seriesTtl,
    @DefaultValue("10m") @NotNull Duration staleAfter,
    @DefaultValue("30s") @NotNull Duration retryAfterFailure,
    @DefaultValue("5s") @NotNull Duration timeout) {

  boolean hasApiKey() {
    return apiKey != null && !apiKey.isBlank();
  }
}
