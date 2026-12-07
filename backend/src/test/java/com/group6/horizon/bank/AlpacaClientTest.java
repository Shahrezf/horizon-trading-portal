package com.group6.horizon.bank;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.group6.horizon.bank.AlpacaClient.AlpacaException;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/** The Alpaca Broker API wire format: auth, request bodies, decimal strings, error mapping. */
class AlpacaClientTest {

  private static final String BASE = "http://localhost:9999";
  private static final String ACCOUNT = "b9b19618-22dd-4e80-8432-fc9e1ba0b27d";
  private static final String FIRM = "8f8d7c2e-1b0a-4c3d-9e8f-7a6b5c4d3e2f";

  private MockRestServiceServer server;
  private AlpacaClient client;

  @BeforeEach
  void setUp() {
    AlpacaProperties props =
        new AlpacaProperties(BASE, "key", "secret", FIRM, Duration.ofSeconds(5), 0, Duration.ZERO);
    RestClient.Builder builder = AlpacaClient.configure(RestClient.builder(), props);
    server = MockRestServiceServer.bindTo(builder).build();
    client = new AlpacaClient(builder.build(), new ObjectMapper(), true);
  }

  @Test
  void createAccountSendsBasicAuthCryptoAgreementAndFakeIdentity() {
    UUID userId = UUID.fromString("11111111-2222-3333-4444-555555555555");
    server
        .expect(requestTo(BASE + "/v1/accounts"))
        .andExpect(method(HttpMethod.POST))
        // "key:secret" in base64
        .andExpect(header("Authorization", "Basic a2V5OnNlY3JldA=="))
        .andExpect(jsonPath("$.contact.email_address").value(SandboxIdentity.email(userId)))
        .andExpect(jsonPath("$.identity.given_name").value("Horizon"))
        .andExpect(jsonPath("$.identity.tax_id_type").value("USA_SSN"))
        .andExpect(jsonPath("$.agreements[1].agreement").value("crypto_agreement"))
        .andExpect(jsonPath("$.enabled_assets[1]").value("crypto"))
        .andRespond(
            withSuccess(
                """
                {"id":"%s","account_number":"930123456","status":"SUBMITTED",
                 "crypto_status":"INACTIVE"}
                """
                    .formatted(ACCOUNT),
                MediaType.APPLICATION_JSON));

    AlpacaClient.Account account =
        client.createAccount(SandboxIdentity.alpacaAccount(userId, "::1"));

    server.verify();
    assertThat(account.id()).isEqualTo(ACCOUNT);
    assertThat(account.status()).isEqualTo("SUBMITTED");
    assertThat(account.active()).isFalse();
  }

  @Test
  void depositSendsIdempotencyKeyAndAmountAsTwoDecimalString() {
    UUID key = UUID.randomUUID();
    server
        .expect(requestTo(BASE + "/v1/accounts/" + ACCOUNT + "/transfers"))
        .andExpect(method(HttpMethod.POST))
        .andExpect(header("Idempotency-Key", key.toString()))
        .andExpect(jsonPath("$.transfer_type").value("ach"))
        .andExpect(jsonPath("$.relationship_id").value("rel-1"))
        .andExpect(jsonPath("$.amount").value("500.00"))
        .andExpect(jsonPath("$.direction").value("INCOMING"))
        .andRespond(
            withSuccess(
                """
                {"id":"tr-1","status":"QUEUED","amount":"500"}
                """,
                MediaType.APPLICATION_JSON));

    AlpacaClient.Transfer transfer =
        client.createAchDeposit(ACCOUNT, "rel-1", new BigDecimal("500"), key);

    server.verify();
    assertThat(transfer.id()).isEqualTo("tr-1");
    assertThat(transfer.complete()).isFalse();
    assertThat(transfer.amount()).isEqualByComparingTo("500");
  }

  @Test
  void cashJournalGoesFromTheFirmAccountWithTheIdempotencyKey() {
    UUID key = UUID.randomUUID();
    server
        .expect(requestTo(BASE + "/v1/journals"))
        .andExpect(method(HttpMethod.POST))
        .andExpect(header("Idempotency-Key", key.toString()))
        .andExpect(jsonPath("$.entry_type").value("JNLC"))
        .andExpect(jsonPath("$.from_account").value(FIRM))
        .andExpect(jsonPath("$.to_account").value(ACCOUNT))
        .andExpect(jsonPath("$.amount").value("500.00"))
        .andRespond(
            withSuccess(
                """
                {"id":"jnl-1","entry_type":"JNLC","status":"executed","net_amount":"500"}
                """,
                MediaType.APPLICATION_JSON));

    AlpacaClient.Journal journal =
        client.createCashJournal(FIRM, ACCOUNT, new BigDecimal("500"), key);

    server.verify();
    assertThat(journal.id()).isEqualTo("jnl-1");
    assertThat(journal.complete()).isTrue();
    assertThat(journal.amount()).isEqualByComparingTo("500");
  }

  @Test
  void journalStatusesMapToDoneFailedOrWaiting() {
    assertThat(new AlpacaClient.Journal("j", "activity_created", null).complete()).isTrue();
    assertThat(new AlpacaClient.Journal("j", "refused", null).failed()).isTrue();
    AlpacaClient.Journal pending = new AlpacaClient.Journal("j", "pending", null);
    assertThat(pending.complete() || pending.failed()).isFalse();
  }

  @Test
  void tradingAccountReadsCashAndCryptoBuyingPowerExactly() {
    server
        .expect(requestTo(BASE + "/v1/trading/accounts/" + ACCOUNT + "/account"))
        .andRespond(
            withSuccess(
                """
                {"cash":"24861.91","buying_power":"49723.82",
                 "non_marginable_buying_power":"24861.91"}
                """,
                MediaType.APPLICATION_JSON));

    AlpacaClient.TradingAccount account = client.getTradingAccount(ACCOUNT);

    assertThat(account.cash().toPlainString()).isEqualTo("24861.91");
    // Crypto is bought against non-marginable buying power, not the 2x margin figure
    assertThat(account.buyingPower().toPlainString()).isEqualTo("24861.91");
  }

  @Test
  void findAccountByEmailMatchesOnlyThatEmail() {
    server
        .expect(requestTo(BASE + "/v1/accounts?query=horizon-x%40example.com"))
        .andRespond(
            withSuccess(
                """
                [{"id":"other","status":"ACTIVE","contact":{"email_address":"someone@example.com"}},
                 {"id":"%s","status":"ACTIVE","crypto_status":"ACTIVE",
                  "contact":{"email_address":"horizon-x@example.com"}}]
                """
                    .formatted(ACCOUNT),
                MediaType.APPLICATION_JSON));

    assertThat(client.findAccountByEmail("horizon-x@example.com"))
        .hasValueSatisfying(a -> assertThat(a.id()).isEqualTo(ACCOUNT));
  }

  @Test
  void anErrorKeepsTheHttpStatusForConflictHandling() {
    server
        .expect(requestTo(BASE + "/v1/accounts/" + ACCOUNT + "/ach_relationships"))
        .andRespond(
            withStatus(HttpStatus.CONFLICT)
                .contentType(MediaType.APPLICATION_JSON)
                .body(
                    """
                    {"code":40910000,"message":"account already has an active relationship"}
                    """));

    assertThatThrownBy(() -> client.createAchRelationship(ACCOUNT, "Horizon Practice", "1", "2"))
        .isInstanceOf(AlpacaException.class)
        .satisfies(e -> assertThat(((AlpacaException) e).httpStatus()).isEqualTo(409))
        .hasMessageContaining("active relationship");
  }

  @Test
  void withoutKeysNothingIsSent() {
    AlpacaClient unconfigured =
        new AlpacaClient(RestClient.builder().baseUrl(BASE).build(), new ObjectMapper(), false);

    assertThatThrownBy(() -> unconfigured.getAccount(ACCOUNT))
        .isInstanceOf(AlpacaException.class)
        .hasMessageContaining("not configured");
  }

  @Test
  void aLiveBaseUrlStopsStartup() {
    assertThatThrownBy(
            () ->
                new AlpacaProperties(
                    "https://broker-api.alpaca.markets",
                    "k",
                    "s",
                    FIRM,
                    Duration.ofSeconds(5),
                    0,
                    Duration.ZERO))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("sandbox");
  }
}
