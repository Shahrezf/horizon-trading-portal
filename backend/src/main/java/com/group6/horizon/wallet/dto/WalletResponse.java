package com.group6.horizon.wallet.dto;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** docs/openapi.yaml Wallet. Money leaves as 2-decimal strings. */
public record WalletResponse(String cashBalance, String buyingPower) {

  public static WalletResponse of(BigDecimal cash, BigDecimal buyingPower) {
    return new WalletResponse(money(cash), money(buyingPower));
  }

  public static String money(BigDecimal value) {
    return value.setScale(2, RoundingMode.HALF_EVEN).toPlainString();
  }
}
