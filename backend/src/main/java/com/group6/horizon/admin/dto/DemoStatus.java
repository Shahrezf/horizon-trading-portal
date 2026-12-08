package com.group6.horizon.admin.dto;

/**
 * docs/openapi.yaml DemoStatus.
 *
 * @param configured DEMO_EMAIL and DEMO_PASSWORD are set, so the demo account can be rebuilt
 * @param email the demo account's email, or null when not configured
 * @param exists the demo account is in the database now
 */
public record DemoStatus(boolean configured, String email, boolean exists) {}
