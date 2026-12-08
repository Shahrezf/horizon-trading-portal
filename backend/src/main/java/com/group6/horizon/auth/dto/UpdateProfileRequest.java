package com.group6.horizon.auth.dto;

import com.group6.horizon.market.Currency;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * docs/openapi.yaml UpdateProfileRequest (F5, G9). Each field is optional and only the ones sent
 * change; at least one is needed. displayName follows the RegisterRequest rules.
 */
public record UpdateProfileRequest(
    @Pattern(regexp = "(?s).*\\S.*", message = "Display name is required.")
        @Size(max = 50, message = "Display name must be at most 50 characters.")
        String displayName,
    Currency displayCurrency) {

  public UpdateProfileRequest(String displayName) {
    this(displayName, null);
  }
}
