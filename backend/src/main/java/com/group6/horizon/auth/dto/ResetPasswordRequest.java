package com.group6.horizon.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** docs/openapi.yaml ResetPasswordRequest (F4). Same password rules as RegisterRequest. */
public record ResetPasswordRequest(
    @NotBlank(message = "This reset link is not valid.") @Size(max = 128) String token,
    @NotBlank(message = "Password is required.")
        @Size(min = 8, max = 128, message = "Password must be 8 to 128 characters.")
        String newPassword) {

  @Override
  public String toString() {
    return "ResetPasswordRequest[token=***, newPassword=***]";
  }
}
