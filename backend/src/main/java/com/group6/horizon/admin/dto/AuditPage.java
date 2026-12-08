package com.group6.horizon.admin.dto;

import java.util.List;

/** docs/openapi.yaml AuditPage: newest first. */
public record AuditPage(List<AuditEntry> items, int page, int size, long totalItems) {}
