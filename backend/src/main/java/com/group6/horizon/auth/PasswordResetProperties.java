package com.group6.horizon.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * {@code app.auth.password-reset.*} (F4). The emailed link is {@code
 * {linkBaseUrl}/reset-password?token=...}. Requests are limited per email (one per {@code
 * cooldown}, {@code maxPerHour} an hour) and per IP ({@code maxPerIpPerHour}).
 */
@Validated
@ConfigurationProperties(prefix = "app.auth.password-reset")
public record PasswordResetProperties(
    @NotBlank String linkBaseUrl,
    @NotNull Duration tokenTtl,
    @NotNull Duration cooldown,
    @Positive int maxPerHour,
    @Positive int maxPerIpPerHour) {}
