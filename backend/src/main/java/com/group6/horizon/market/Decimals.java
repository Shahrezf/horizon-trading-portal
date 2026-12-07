package com.group6.horizon.market;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Formats BigDecimals as the decimal strings docs/openapi.yaml promises. Never via double. */
public final class Decimals {

  private static final BigDecimal ZERO = BigDecimal.ZERO;

  private Decimals() {}

  /**
   * {@code Price}: 2 places from $1 up, otherwise up to 8 (so $0.000012 stays visible). At least 2
   * places either way.
   */
  public static String price(BigDecimal value) {
    BigDecimal v = value == null ? ZERO : value.abs();
    if (v.compareTo(BigDecimal.ONE) >= 0) {
      return v.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }
    BigDecimal small = v.setScale(8, RoundingMode.HALF_UP).stripTrailingZeros();
    if (small.scale() < 2) {
      small = small.setScale(2, RoundingMode.UNNECESSARY);
    }
    return small.toPlainString();
  }

  /** {@code Percent}: 4 places, sign kept ("-0.8000"). Missing becomes "0.0000". */
  public static String percent(BigDecimal value) {
    return (value == null ? ZERO : value).setScale(4, RoundingMode.HALF_UP).toPlainString();
  }

  /** {@code Money}: exactly 2 places. Missing becomes "0.00". */
  public static String money(BigDecimal value) {
    return (value == null ? ZERO : value).setScale(2, RoundingMode.HALF_UP).toPlainString();
  }
}
