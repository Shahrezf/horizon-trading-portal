package com.group6.horizon.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** docs/openapi.yaml ChangePasswordRequest (F5). Same new-password rules as RegisterRequest. */
public record ChangePasswordRequest(
    @NotBlank(message = "Enter your current password.")
        @Size(max = 128, message = "Password must be at most 128 characters.")
        String currentPassword,
    @NotBlank(message = "Password is required.")
        @Size(min = 8, max = 128, message = "Password must be 8 to 128 characters.")
        String newPassword) {

  @Override
  public String toString() {
    return "ChangePasswordRequest[currentPassword=***, newPassword=***]";
  }
}
