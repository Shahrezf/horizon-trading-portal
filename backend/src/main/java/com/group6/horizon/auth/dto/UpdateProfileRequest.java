package com.group6.horizon.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** docs/openapi.yaml UpdateProfileRequest (F5). Same rules as RegisterRequest.displayName. */
public record UpdateProfileRequest(
    @NotBlank(message = "Display name is required.")
        @Size(max = 50, message = "Display name must be at most 50 characters.")
        String displayName) {}
