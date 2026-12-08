package com.group6.horizon.demo;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * {@code app.demo}: the optional demo account for presentations. Off unless {@code
 * DEMO_SEED_ENABLED=true}. The password comes only from {@code DEMO_PASSWORD}; it is never in code
 * or logs.
 *
 * @param enabled create the demo account at startup if it does not exist
 * @param email the demo account's email (sign-in name)
 * @param password its password, 8 to 128 characters
 * @param displayName the name shown in the app
 * @param reset delete and rebuild the account (and only that account) if it already exists
 */
@ConfigurationProperties(prefix = "app.demo")
public record DemoAccountProperties(
    @DefaultValue("false") boolean enabled,
    String email,
    String password,
    @DefaultValue("Demo Investor") String displayName,
    @DefaultValue("false") boolean reset) {}
