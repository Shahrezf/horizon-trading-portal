package com.group6.horizon.market;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.group6.horizon.common.ApiException;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

/** Amounts typed in CAD become USD without ever taking more than was typed (G9). */
class FxTest {

  @Test
  void cadIsConvertedAndRoundedDownToTheCent() {
    assertThat(Fx.toUsd(new BigDecimal("125.00"), new BigDecimal("1.250000")))
        .isEqualByComparingTo("100.00");
    // 100 / 1.385 = 72.2021...: rounded down, never up
    assertThat(Fx.toUsd(new BigDecimal("100.00"), new BigDecimal("1.385000")))
        .isEqualByComparingTo("72.20");
    assertThat(Fx.toUsd(new BigDecimal("100.00"), new BigDecimal("1.385000")).scale()).isEqualTo(2);
  }

  @Test
  void lessThanOneUsCentIsRefused() {
    assertThatThrownBy(() -> Fx.toUsd(new BigDecimal("0.01"), new BigDecimal("1.385000")))
        .isInstanceOf(ApiException.class);
  }

  @Test
  void ratesAreSentWithSixDecimals() {
    assertThat(Fx.rate(new BigDecimal("1.385"))).isEqualTo("1.385000");
    assertThat(Fx.rate(null)).isNull();
  }
}
