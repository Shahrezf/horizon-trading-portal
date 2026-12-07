package com.group6.horizon.bank;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * {@code app.alpaca.*}: the Alpaca Broker API sandbox (FR-02, FR-03). Key and secret are optional
 * so the app starts without them (CI, a teammate without keys); calls then fail with BROKER_ERROR.
 * The base URL must be the sandbox host ({@link SandboxGuard}).
 *
 * @param firmAccountId the firm (sweep) account that wallet deposits are journaled from (JNLC).
 *     Optional like the keys: without it, deposits fail with BROKER_ERROR
 * @param pollAttempts how many times to re-read an account or transfer that is still settling
 * @param pollInterval wait between those reads
 */
@Validated
@ConfigurationProperties(prefix = "app.alpaca")
public record AlpacaProperties(
    @DefaultValue(AlpacaProperties.SANDBOX_URL) @NotBlank String baseUrl,
    String key,
    String secret,
    String firmAccountId,
    @DefaultValue("15s") @NotNull Duration timeout,
    @DefaultValue("5") @Min(0) int pollAttempts,
    @DefaultValue("1s") @NotNull Duration pollInterval) {

  static final String SANDBOX_HOST = "broker-api.sandbox.alpaca.markets";
  static final String SANDBOX_URL = "https://" + SANDBOX_HOST;

  public AlpacaProperties {
    SandboxGuard.requireSandbox("Alpaca", baseUrl, SANDBOX_HOST);
  }

  boolean configured() {
    return key != null && !key.isBlank() && secret != null && !secret.isBlank();
  }

  boolean firmAccountConfigured() {
    return firmAccountId != null && !firmAccountId.isBlank();
  }
}
