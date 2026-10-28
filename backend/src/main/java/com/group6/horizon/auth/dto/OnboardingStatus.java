package com.group6.horizon.auth.dto;

/** docs/openapi.yaml OnboardingStatus. */
public record OnboardingStatus(boolean bankLinked, boolean walletFunded, boolean complete) {

  // TODO(shahrez, FR-02): derive from linked_accounts and deposits once those tables exist
  public static final OnboardingStatus NOT_STARTED = new OnboardingStatus(false, false, false);
}
