package com.group6.horizon.wallet.dto;

import java.time.Instant;
import java.util.UUID;

/** docs/openapi.yaml Deposit. Money as 2-decimal strings. */
public record DepositResponse(
    UUID id,
    UUID linkedAccountId,
    String amount,
    String status,
    String cashBalance,
    Instant createdAt) {}
