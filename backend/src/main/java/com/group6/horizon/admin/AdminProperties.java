package com.group6.horizon.admin;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * {@code app.admin}: who is an admin (FR-12).
 *
 * @param emails accounts given the ADMIN role at startup ({@code ADMIN_EMAILS}, comma-separated).
 *     The list is the whole truth: an admin not on it goes back to TRADER. Empty means no admins.
 */
@ConfigurationProperties(prefix = "app.admin")
public record AdminProperties(@DefaultValue List<String> emails) {}
