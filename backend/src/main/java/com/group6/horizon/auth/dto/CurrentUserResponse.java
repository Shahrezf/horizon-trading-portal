package com.group6.horizon.auth.dto;

import com.group6.horizon.auth.Role;
import com.group6.horizon.auth.User;
import com.group6.horizon.market.Currency;
import java.util.UUID;

/** docs/openapi.yaml CurrentUser. */
public record CurrentUserResponse(
    UUID id,
    String email,
    String displayName,
    Role role,
    boolean emailVerified,
    OnboardingStatus onboarding,
    Currency displayCurrency,
    boolean tourSeen) {

  public static CurrentUserResponse from(User user, OnboardingStatus onboarding) {
    return new CurrentUserResponse(
        user.getId(),
        user.getEmail(),
        user.getDisplayName(),
        user.getRole(),
        user.isEmailVerified(),
        onboarding,
        user.getDisplayCurrency(),
        user.hasSeenTour());
  }
}
