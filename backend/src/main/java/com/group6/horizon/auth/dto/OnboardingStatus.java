package com.group6.horizon.auth.dto;

/** docs/openapi.yaml OnboardingStatus. */
public record OnboardingStatus(
    boolean bankLinked, boolean walletFunded, boolean depositPending, boolean complete) {

  /** A brand-new account. Everyone else gets theirs from OnboardingService (T11). */
  public static final OnboardingStatus NOT_STARTED =
      new OnboardingStatus(false, false, false, false);
}
