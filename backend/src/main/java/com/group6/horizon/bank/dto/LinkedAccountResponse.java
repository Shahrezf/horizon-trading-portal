package com.group6.horizon.bank.dto;

import java.time.Instant;
import java.util.UUID;

/** docs/openapi.yaml LinkedAccount. Never carries the full account number. */
public record LinkedAccountResponse(
    UUID id,
    String institutionName,
    String accountName,
    String mask,
    String bankBalance,
    String status,
    Instant linkedAt) {}
