package com.group6.horizon.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** docs/openapi.yaml RegisterRequest. Messages are shown under the matching input (TC001). */
public record RegisterRequest(
    @NotBlank(message = "Email is required.")
        @Email(message = "Enter a valid email address.")
        @Size(max = 254, message = "Email must be at most 254 characters.")
        String email,
    @NotBlank(message = "Password is required.")
        @Size(min = 8, max = 128, message = "Password must be 8 to 128 characters.")
        String password,
    @NotBlank(message = "Display name is required.")
        @Size(max = 50, message = "Display name must be at most 50 characters.")
        String displayName) {

  @Override
  public String toString() {
    return "RegisterRequest[email=" + email + ", password=***, displayName=" + displayName + "]";
  }
}
