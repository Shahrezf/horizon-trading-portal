package com.group6.horizon.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** {@code app.auth.*}: JWT signing key and token lifetimes (FR-01, NFR-03). */
@Validated
@ConfigurationProperties(prefix = "app.auth")
public record AuthProperties(
    @NotBlank(message = "JWT_SIGNING_KEY is not set (generate with: openssl rand -base64 48)")
        String signingKey,
    @NotNull Duration accessTtl,
    @NotNull Duration refreshTtl) {}
