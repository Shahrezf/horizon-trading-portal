package com.group6.horizon.admin.dto;

import java.time.Instant;
import java.util.Map;

/**
 * docs/openapi.yaml AuditEntry: one audit_log row for the admin view (FR-12, TC021).
 *
 * @param userEmail the account's email, or null when no user is known or it was deleted
 */
public record AuditEntry(
    long id,
    Instant createdAt,
    String eventType,
    String userEmail,
    String ip,
    Map<String, Object> detail) {}
