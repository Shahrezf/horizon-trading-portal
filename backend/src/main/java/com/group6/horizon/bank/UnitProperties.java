package com.group6.horizon.bank;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.math.BigDecimal;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * {@code app.unit.*}: the Unit sandbox (FR-02, FR-03). The org API token is optional so the app
 * starts without it; calls then fail with BANK_PROVIDER_ERROR. The base URL must be the sandbox
 * host ({@link SandboxGuard}).
 *
 * @param startingBalance practice money paid into each new Unit account by a sandbox simulation
 * @param walletRoutingNumber routing number the outgoing ACH to the Alpaca wallet is addressed to.
 *     The two sandboxes are not connected, so this only has to be a valid ABA number.
 */
@Validated
@ConfigurationProperties(prefix = "app.unit")
public record UnitProperties(
    @DefaultValue(UnitProperties.SANDBOX_URL) @NotBlank String baseUrl,
    String apiToken,
    @DefaultValue("60s") @NotNull Duration timeout,
    @DefaultValue("10000.00") @NotNull @DecimalMin("0.00") BigDecimal startingBalance,
    @DefaultValue("812345673") @Pattern(regexp = "^[0-9]{9}$") String walletRoutingNumber) {

  static final String SANDBOX_HOST = "api.s.unit.sh";
  static final String SANDBOX_URL = "https://" + SANDBOX_HOST;

  public UnitProperties {
    SandboxGuard.requireSandbox("Unit", baseUrl, SANDBOX_HOST);
  }

  boolean configured() {
    return apiToken != null && !apiToken.isBlank();
  }
}
