package com.group6.horizon.admin.dto;

/** docs/openapi.yaml DemoResetResult: what the rebuilt demo account holds. */
public record DemoResetResult(String email, int trades, int conversions, String cashBalance) {}
