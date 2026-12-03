package com.group6.horizon.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * {@code app.auth.email-verification.*} (FR-01). {@code linkBaseUrl} is the frontend origin the
 * emailed link points at; the link is {@code {linkBaseUrl}/verify-email?token=...}.
 */
@Validated
@ConfigurationProperties(prefix = "app.auth.email-verification")
public record EmailVerificationProperties(
    @NotBlank String linkBaseUrl,
    @NotNull Duration tokenTtl,
    @NotNull Duration resendCooldown,
    @Positive int maxSendsPerDay) {}
