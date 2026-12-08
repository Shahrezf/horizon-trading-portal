package com.group6.horizon.market;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectReader;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Thin HTTP client for the two CoinGecko endpoints Horizon uses. Numbers are read as BigDecimal
 * straight from the JSON text, never through double. Any failure (timeout, 429, bad JSON) becomes a
 * {@link CoinGeckoException}; {@link MarketService} decides what to serve instead (NFR-05).
 */
@Component
public class CoinGeckoClient {

  /** One row of {@code /coins/markets}. Optional numbers are null when CoinGecko omits them. */
  public record MarketRow(
      String id,
      String name,
      String imageUrl,
      BigDecimal price,
      BigDecimal change24hPercent,
      BigDecimal marketCap,
      BigDecimal volume24h,
      BigDecimal high24h,
      BigDecimal low24h,
      List<BigDecimal> sparkline7d) {}

  /** One {@code /ohlc} candle; {@code time} is the open time in Unix milliseconds. */
  public record CandleRow(
      long time, BigDecimal open, BigDecimal high, BigDecimal low, BigDecimal close) {}

  /** One {@code /market_chart} price; {@code time} is Unix milliseconds. */
  public record PriceRow(long time, BigDecimal price) {}

  public static class CoinGeckoException extends RuntimeException {
    CoinGeckoException(String message, Throwable cause) {
      super(message, cause);
    }
  }

  private final RestClient http;
  private final ObjectReader json;

  @Autowired
  public CoinGeckoClient(
      RestClient.Builder builder, CoinGeckoProperties props, ObjectMapper objectMapper) {
    this(configure(builder, props).requestFactory(timeouts(props)).build(), objectMapper);
  }

  /** For tests: a RestClient already bound to a mock server. */
  CoinGeckoClient(RestClient http, ObjectMapper objectMapper) {
    this.http = http;
    this.json = objectMapper.reader().with(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
  }

  static RestClient.Builder configure(RestClient.Builder builder, CoinGeckoProperties props) {
    RestClient.Builder b =
        builder
            .baseUrl(props.baseUrl())
            .defaultHeader("Accept", MediaType.APPLICATION_JSON_VALUE)
            .defaultHeader("User-Agent", "horizon-practice-portal");
    if (props.hasApiKey()) {
      b = b.defaultHeader(props.apiKeyHeader(), props.apiKey());
    }
    return b;
  }

  private static SimpleClientHttpRequestFactory timeouts(CoinGeckoProperties props) {
    SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
    factory.setConnectTimeout(props.timeout());
    factory.setReadTimeout(props.timeout());
    return factory;
  }

  /** Prices, 24h stats and a 7-day hourly sparkline for the given coins, in one call. */
  public List<MarketRow> markets(List<String> ids) {
    JsonNode root =
        get(
            "/coins/markets?vs_currency=usd&ids={ids}&sparkline=true"
                + "&price_change_percentage=24h&per_page=250&page=1",
            String.join(",", ids));
    if (!root.isArray()) {
      throw new CoinGeckoException("Unexpected /coins/markets response", null);
    }
    List<MarketRow> rows = new ArrayList<>();
    for (JsonNode n : root) {
      List<BigDecimal> spark = new ArrayList<>();
      for (JsonNode p : n.path("sparkline_in_7d").path("price")) {
        if (p.isNumber()) {
          spark.add(p.decimalValue());
        }
      }
      rows.add(
          new MarketRow(
              n.path("id").asText(),
              n.path("name").asText(),
              n.hasNonNull("image") ? n.get("image").asText() : null,
              decimal(n, "current_price"),
              decimal(n, "price_change_percentage_24h"),
              decimal(n, "market_cap"),
              decimal(n, "total_volume"),
              decimal(n, "high_24h"),
              decimal(n, "low_24h"),
              spark));
    }
    return rows;
  }

  /** Candles, oldest first: {@code [[time_ms, open, high, low, close], ...]}. */
  public List<CandleRow> ohlc(String id, int days) {
    JsonNode root = get("/coins/{id}/ohlc?vs_currency=usd&days={days}", id, days);
    if (!root.isArray()) {
      throw new CoinGeckoException("Unexpected /ohlc response", null);
    }
    List<CandleRow> candles = new ArrayList<>();
    for (JsonNode c : root) {
      if (c.size() < 5) {
        continue;
      }
      candles.add(
          new CandleRow(
              c.get(0).asLong(),
              c.get(1).decimalValue(),
              c.get(2).decimalValue(),
              c.get(3).decimalValue(),
              c.get(4).decimalValue()));
    }
    return candles;
  }

  /**
   * Prices, oldest first, from {@code /market_chart}. For {@code days=1} CoinGecko gives a point
   * about every 5 minutes, finer than the 30-minute candles (F7).
   */
  public List<PriceRow> marketChart(String id, int days) {
    JsonNode root = get("/coins/{id}/market_chart?vs_currency=usd&days={days}", id, days);
    JsonNode prices = root.path("prices");
    if (!prices.isArray()) {
      throw new CoinGeckoException("Unexpected /market_chart response", null);
    }
    List<PriceRow> rows = new ArrayList<>();
    for (JsonNode p : prices) {
      if (p.size() >= 2 && p.get(1).isNumber()) {
        rows.add(new PriceRow(p.get(0).asLong(), p.get(1).decimalValue()));
      }
    }
    return rows;
  }

  /**
   * CAD per 1 USD (G9), from {@code /exchange_rates}, which prices every currency in BTC: the CAD
   * value divided by the USD value.
   */
  public BigDecimal usdToCad() {
    JsonNode rates = get("/exchange_rates").path("rates");
    BigDecimal usd = decimal(rates.path("usd"), "value");
    BigDecimal cad = decimal(rates.path("cad"), "value");
    if (usd == null || cad == null || usd.signum() <= 0 || cad.signum() <= 0) {
      throw new CoinGeckoException("Unexpected /exchange_rates response", null);
    }
    return cad.divide(usd, Fx.RATE_SCALE, RoundingMode.HALF_UP);
  }

  private JsonNode get(String uri, Object... vars) {
    try {
      String body = http.get().uri(uri, vars).retrieve().body(String.class);
      if (body == null) {
        throw new CoinGeckoException("Empty CoinGecko response", null);
      }
      return json.readTree(body);
    } catch (RestClientException | java.io.IOException e) {
      throw new CoinGeckoException("CoinGecko request failed: " + e.getMessage(), e);
    }
  }

  private static BigDecimal decimal(JsonNode n, String field) {
    JsonNode v = n.get(field);
    return v != null && v.isNumber() ? v.decimalValue() : null;
  }
}
