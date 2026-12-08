package com.group6.horizon.market;

import com.group6.horizon.common.ApiException;
import java.math.BigDecimal;
import java.math.RoundingMode;

/** USD to CAD conversion for amounts typed in CAD (G9). Money stays in USD. */
public final class Fx {

  /** Rates are CAD per 1 USD, kept to 6 decimal places. */
  public static final int RATE_SCALE = 6;

  private Fx() {}

  /**
   * A CAD amount the user typed, in USD for the ledger. Rounded down to the cent, so an order or
   * deposit never takes more than the CAD amount typed. Less than one US cent is refused.
   */
  public static BigDecimal toUsd(BigDecimal cad, BigDecimal usdToCad) {
    BigDecimal usd = cad.divide(usdToCad, 2, RoundingMode.DOWN);
    if (usd.signum() <= 0) {
      throw ApiException.invalidField("amount", "That is less than one US cent.");
    }
    return usd;
  }

  /** A rate as the API sends it ("1.385000"), or null when there is none. */
  public static String rate(BigDecimal usdToCad) {
    return usdToCad == null
        ? null
        : usdToCad.setScale(RATE_SCALE, RoundingMode.HALF_UP).toPlainString();
  }
}
