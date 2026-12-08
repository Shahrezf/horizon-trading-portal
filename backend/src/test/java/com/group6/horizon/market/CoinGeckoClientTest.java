package com.group6.horizon.market;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.group6.horizon.market.CoinGeckoClient.CandleRow;
import com.group6.horizon.market.CoinGeckoClient.CoinGeckoException;
import com.group6.horizon.market.CoinGeckoClient.MarketRow;
import com.group6.horizon.market.CoinGeckoClient.PriceRow;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/** The CoinGecko wire format: URLs, API key header and exact decimals. */
class CoinGeckoClientTest {

  private static final String BASE = "https://api.coingecko.test/api/v3";

  private MockRestServiceServer server;
  private CoinGeckoClient client;

  @BeforeEach
  void setUp() {
    CoinGeckoProperties props =
        new CoinGeckoProperties(
            BASE,
            "test-key",
            "x-cg-demo-api-key",
            Duration.ofMinutes(2),
            Duration.ofMinutes(10),
            Duration.ofMinutes(3),
            Duration.ofMinutes(10),
            Duration.ofSeconds(30),
            Duration.ofSeconds(5));
    RestClient.Builder builder = CoinGeckoClient.configure(RestClient.builder(), props);
    server = MockRestServiceServer.bindTo(builder).build();
    client = new CoinGeckoClient(builder.build(), new ObjectMapper());
  }

  @Test
  void marketsSendsTheKeyAndReadsPricesExactly() {
    server
        .expect(requestTo(Matchers.startsWith(BASE + "/coins/markets")))
        .andExpect(queryParam("vs_currency", "usd"))
        // The URI template encodes the comma; CoinGecko decodes it as usual
        .andExpect(queryParam("ids", "bitcoin%2Cethereum"))
        .andExpect(queryParam("sparkline", "true"))
        .andExpect(header("x-cg-demo-api-key", "test-key"))
        .andRespond(
            withSuccess(
                """
                [{"id":"bitcoin","name":"Bitcoin","image":"https://img.test/btc.png",
                  "current_price":65012.34,"price_change_percentage_24h":-0.81234,
                  "market_cap":1280000000000,"total_volume":25000000000.5,
                  "high_24h":65500.1,"low_24h":64000,
                  "sparkline_in_7d":{"price":[64000.123456789,65012.34]}},
                 {"id":"ethereum","name":"Ethereum","current_price":0.1,
                  "price_change_percentage_24h":null}]
                """,
                MediaType.APPLICATION_JSON));

    List<MarketRow> rows = client.markets(List.of("bitcoin", "ethereum"));

    server.verify();
    MarketRow btc = rows.get(0);
    assertThat(btc.price()).isEqualByComparingTo("65012.34");
    assertThat(btc.price().toPlainString()).isEqualTo("65012.34");
    assertThat(btc.change24hPercent()).isEqualByComparingTo("-0.81234");
    assertThat(btc.sparkline7d().get(0)).isEqualTo(new BigDecimal("64000.123456789"));
    assertThat(btc.imageUrl()).isEqualTo("https://img.test/btc.png");
    MarketRow eth = rows.get(1);
    assertThat(eth.change24hPercent()).isNull();
    assertThat(eth.imageUrl()).isNull();
    assertThat(eth.sparkline7d()).isEmpty();
  }

  @Test
  void ohlcReadsCandleArrays() {
    server
        .expect(requestTo(BASE + "/coins/bitcoin/ohlc?vs_currency=usd&days=7"))
        .andRespond(
            withSuccess(
                "[[1767225600000,65000.1,65500,64800,65100.25]]", MediaType.APPLICATION_JSON));

    List<CandleRow> candles = client.ohlc("bitcoin", 7);

    assertThat(candles).hasSize(1);
    assertThat(candles.get(0).time()).isEqualTo(1_767_225_600_000L);
    assertThat(candles.get(0).close()).isEqualByComparingTo("65100.25");
  }

  @Test
  void marketChartReadsPricePairsExactly() {
    server
        .expect(requestTo(BASE + "/coins/bitcoin/market_chart?vs_currency=usd&days=1"))
        .andRespond(
            withSuccess(
                "{\"prices\":[[1767225600000,65000.123456789],[1767225900000,65010]],"
                    + "\"market_caps\":[],\"total_volumes\":[]}",
                MediaType.APPLICATION_JSON));

    List<PriceRow> rows = client.marketChart("bitcoin", 1);

    assertThat(rows).hasSize(2);
    assertThat(rows.get(0).time()).isEqualTo(1_767_225_600_000L);
    assertThat(rows.get(0).price()).isEqualByComparingTo("65000.123456789");
  }

  @Test
  void exchangeRatesGiveCadPerUsd() {
    // G9: every rate is priced in BTC, so CAD per USD is cad.value / usd.value
    server
        .expect(requestTo(BASE + "/exchange_rates"))
        .andExpect(header("x-cg-demo-api-key", "test-key"))
        .andRespond(
            withSuccess(
                "{\"rates\":{\"btc\":{\"value\":1},\"usd\":{\"value\":100000.0},"
                    + "\"cad\":{\"value\":138512.34}}}",
                MediaType.APPLICATION_JSON));

    assertThat(client.usdToCad()).isEqualByComparingTo("1.385123");
  }

  @Test
  void exchangeRatesWithoutCadAreAnError() {
    server
        .expect(requestTo(BASE + "/exchange_rates"))
        .andRespond(withSuccess("{\"rates\":{\"usd\":{\"value\":1}}}", MediaType.APPLICATION_JSON));

    assertThatThrownBy(() -> client.usdToCad()).isInstanceOf(CoinGeckoException.class);
  }

  @Test
  void rateLimitBecomesCoinGeckoException() {
    // TC012: a 429 must not reach the user as a 500
    server
        .expect(requestTo(Matchers.startsWith(BASE + "/coins/markets")))
        .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));

    assertThatThrownBy(() -> client.markets(List.of("bitcoin")))
        .isInstanceOf(CoinGeckoException.class);
  }
}
