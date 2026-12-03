package com.group6.horizon.auth.dto;

/** docs/openapi.yaml OnboardingStatus. */
public record OnboardingStatus(boolean bankLinked, boolean walletFunded, boolean complete) {

  // TODO(shahrez, FR-02): derive from bank_accounts, brokerage_accounts and deposits (T11)
  public static final OnboardingStatus NOT_STARTED = new OnboardingStatus(false, false, false);
}
