package com.group6.horizon.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** docs/openapi.yaml VerifyEmailRequest: the token from the emailed link. */
public record VerifyEmailRequest(
    @NotBlank(message = "Verification token is required.") @Size(max = 128) String token) {}
