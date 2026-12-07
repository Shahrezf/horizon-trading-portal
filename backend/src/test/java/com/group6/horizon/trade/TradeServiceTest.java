package com.group6.horizon.trade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.group6.horizon.common.ApiException;
import com.group6.horizon.market.TrackedAsset;
import com.group6.horizon.market.TradeQuote;
import com.group6.horizon.market.dto.Freshness;
import com.group6.horizon.trade.TradeService.Fill;
import com.group6.horizon.trade.dto.TradeRequest;
import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;

/** Pricing and idempotency rules of the trade engine, without a database. */
class TradeServiceTest {

  private static TradeQuote quote(String price) {
    return new TradeQuote(
        TrackedAsset.ETH, new BigDecimal(price), new Freshness(false, "live", Instant.EPOCH));
  }

  private static TradeRequest byQuantity(Side side, String quantity) {
    return new TradeRequest("eth", side, new BigDecimal(quantity), null);
  }

  private static TradeRequest byAmount(Side side, String amount) {
    return new TradeRequest("eth", side, null, new BigDecimal(amount));
  }

  @Test
  void anAmountBuysWhatItCanRoundedDown() {
    Fill fill = TradeService.price(byAmount(Side.BUY, "100.00"), quote("3000.00"));

    assertThat(fill.symbol()).isEqualTo("ETH");
    assertThat(fill.quantity()).isEqualByComparingTo("0.03333333");
    assertThat(fill.total()).isEqualByComparingTo("100.00");
  }

  @Test
  void centsRoundInHorizonsFavour() {
    // Worth under a cent either way: refused rather than rounded up to one
    assertThatThrownBy(
            () -> TradeService.price(byQuantity(Side.BUY, "0.00000333"), quote("3000.00")))
        .isInstanceOf(ApiException.class);

    // 0.333 x 3000.01 = 999.00333
    assertThat(TradeService.price(byQuantity(Side.BUY, "0.333"), quote("3000.01")).total())
        .isEqualByComparingTo("999.01");
    assertThat(TradeService.price(byQuantity(Side.SELL, "0.333"), quote("3000.01")).total())
        .isEqualByComparingTo("999.00");
  }

  @Test
  void anAmountTooSmallForOneUnitIsRefused() {
    assertThatThrownBy(() -> TradeService.price(byAmount(Side.BUY, "0.01"), quote("67000000000")))
        .isInstanceOfSatisfying(
            ApiException.class, e -> assertThat(e.getFieldErrors()).containsKey("amount"));
  }

  @Test
  void theSameOrderWrittenDifferentlyHashesTheSame() {
    assertThat(TradeService.requestHash(byQuantity(Side.BUY, "0.5")))
        .isEqualTo(
            TradeService.requestHash(
                new TradeRequest(" ETH ", Side.BUY, new BigDecimal("0.50000000"), null)));
    assertThat(TradeService.requestHash(byQuantity(Side.BUY, "0.5")))
        .isNotEqualTo(TradeService.requestHash(byQuantity(Side.SELL, "0.5")))
        .isNotEqualTo(TradeService.requestHash(byAmount(Side.BUY, "0.5")));
  }
}
