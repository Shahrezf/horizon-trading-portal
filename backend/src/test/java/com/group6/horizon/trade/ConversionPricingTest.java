package com.group6.horizon.trade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.group6.horizon.common.ApiException;
import com.group6.horizon.market.TrackedAsset;
import com.group6.horizon.market.TradeQuote;
import com.group6.horizon.market.dto.Freshness;
import com.group6.horizon.trade.dto.ConversionRequest;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The conversion rounding rules (F8): proceeds down, fee up with a $0.01 minimum, coins down. */
class ConversionPricingTest {

  private static List<TradeQuote> quotes(String fromPrice, String toPrice) {
    Freshness live = new Freshness(false, "live", Instant.parse("2026-12-07T12:00:00Z"));
    return List.of(
        new TradeQuote(
            TrackedAsset.fromSymbol("SOL").orElseThrow(), new BigDecimal(fromPrice), live),
        new TradeQuote(
            TrackedAsset.fromSymbol("ETH").orElseThrow(), new BigDecimal(toPrice), live));
  }

  private static ConversionRequest byQuantity(String q) {
    return new ConversionRequest("SOL", "ETH", new BigDecimal(q), null);
  }

  @Test
  void proceedsRoundDownFeeRoundsUpAndCoinsRoundDown() {
    // 0.333 x 123.45 = 41.10885 -> 41.10; fee 0.2055 -> 0.21; 40.89 / 2500 = 0.016356
    ConversionService.Quote q =
        ConversionService.price(byQuantity("0.333"), quotes("123.45", "2500.00"));
    assertThat(q.proceeds()).isEqualByComparingTo("41.10");
    assertThat(q.fee()).isEqualByComparingTo("0.21");
    assertThat(q.toQuantity()).isEqualByComparingTo("0.016356");
  }

  @Test
  void theFeeIsAtLeastOneCent() {
    // $0.50 proceeds: 0.5% is a quarter cent, charged as $0.01
    ConversionService.Quote q =
        ConversionService.price(byQuantity("0.005"), quotes("100.00", "2500.00"));
    assertThat(q.fee()).isEqualByComparingTo("0.01");
    assertThat(q.toQuantity()).isEqualByComparingTo("0.000196");
  }

  @Test
  void theToQuantityIsTruncatedToEightPlaces() {
    // 1 x 100 = 100.00; fee 0.50; 99.50 / 3 = 33.1666666666... -> 33.16666666
    ConversionService.Quote q = ConversionService.price(byQuantity("1"), quotes("100.00", "3.00"));
    assertThat(q.toQuantity()).isEqualByComparingTo("33.16666666");
  }

  @Test
  void byAmountTheFromQuantityRoundsDown() {
    ConversionService.Quote q =
        ConversionService.price(
            new ConversionRequest("SOL", "ETH", null, new BigDecimal("10.00")),
            quotes("3.00", "2500.00"));
    assertThat(q.fromQuantity()).isEqualByComparingTo("3.33333333");
    assertThat(q.proceeds()).isEqualByComparingTo("9.99");
  }

  @Test
  void tooSmallToCoverTheFeeIsRefused() {
    assertThatThrownBy(
            () -> ConversionService.price(byQuantity("0.0001"), quotes("100.00", "2500.00")))
        .isInstanceOfSatisfying(
            ApiException.class,
            e -> assertThat(e.getFieldErrors().get("quantity")).contains("too small"));
  }

  @Test
  void theRateIsTenSignificantDigits() {
    assertThat(ConversionService.rate(new BigDecimal("100"), new BigDecimal("50000")))
        .isEqualTo("0.002");
    assertThat(ConversionService.rate(new BigDecimal("100"), new BigDecimal("3")))
        .isEqualTo("33.33333333");
  }
}
