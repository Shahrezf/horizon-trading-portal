package com.group6.horizon.market;

import static org.assertj.core.api.Assertions.assertThat;

import com.group6.horizon.TestAuthKey;
import com.group6.horizon.TestcontainersConfiguration;
import com.group6.horizon.mail.RecordingEmailSender;
import com.group6.horizon.market.CoinGeckoClient.MarketRow;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** price_snapshots (V7) round trip against Postgres (T3, NFR-05, TC026). */
@SpringBootTest
@Import({TestcontainersConfiguration.class, RecordingEmailSender.Config.class})
class PriceSnapshotStoreIntegrationTest {

  @Autowired private PriceSnapshotStore store;
  @Autowired private JdbcTemplate jdbc;

  @DynamicPropertySource
  static void authKey(DynamicPropertyRegistry registry) {
    TestAuthKey.register(registry);
  }

  @BeforeEach
  void clear() {
    jdbc.execute("TRUNCATE price_snapshots");
  }

  @Test
  void savedPricesComeBackExactly() {
    Instant at = Instant.parse("2026-12-07T12:00:00Z");
    store.save(List.of(row("bitcoin", "65012.123456789"), row("dogecoin", "0.000012345")), at);

    PriceSnapshotStore.Saved saved = store.load().orElseThrow();

    assertThat(saved.fetchedAt()).isEqualTo(at);
    assertThat(saved.rows()).extracting(MarketRow::id).containsExactly("bitcoin", "dogecoin");
    MarketRow btc = saved.rows().get(0);
    assertThat(btc.price()).isEqualByComparingTo("65012.123456789");
    assertThat(btc.name()).isEqualTo("Name bitcoin");
    assertThat(btc.marketCap()).isEqualByComparingTo("1280000000000.50");
    assertThat(btc.sparkline7d()).hasSize(2);
    assertThat(btc.sparkline7d().get(1)).isEqualByComparingTo("2.5");
  }

  @Test
  void aNewFetchOverwritesTheOldOne() {
    store.save(List.of(row("bitcoin", "60000")), Instant.parse("2026-12-07T12:00:00Z"));
    Instant later = Instant.parse("2026-12-07T12:02:00Z");
    store.save(List.of(row("bitcoin", "61000")), later);

    PriceSnapshotStore.Saved saved = store.load().orElseThrow();

    assertThat(saved.rows()).hasSize(1);
    assertThat(saved.rows().get(0).price()).isEqualByComparingTo("61000");
    assertThat(saved.fetchedAt()).isEqualTo(later);
  }

  @Test
  void nothingSavedIsEmpty() {
    assertThat(store.load()).isEmpty();
  }

  private static MarketRow row(String id, String price) {
    return new MarketRow(
        id,
        "Name " + id,
        "https://example.test/" + id + ".png",
        new BigDecimal(price),
        new BigDecimal("1.2345"),
        new BigDecimal("1280000000000.50"),
        new BigDecimal("48000000000"),
        new BigDecimal(price),
        new BigDecimal(price),
        List.of(BigDecimal.ONE, new BigDecimal("2.5")));
  }
}
