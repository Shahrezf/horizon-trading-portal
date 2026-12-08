package com.group6.horizon.auth;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * {@code app.auth.login-limit.*} (F3): failed logins allowed per email and per IP in a sliding
 * window before login is refused with 429. The IP limit is higher because a campus or office
 * network shares one address.
 */
@Validated
@ConfigurationProperties(prefix = "app.auth.login-limit")
public record LoginLimitProperties(
    @Positive int maxPerEmail, @Positive int maxPerIp, @NotNull Duration window) {}
