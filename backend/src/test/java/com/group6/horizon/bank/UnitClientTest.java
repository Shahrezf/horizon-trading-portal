package com.group6.horizon.bank;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.group6.horizon.bank.UnitClient.UnitException;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/** The Unit JSON:API wire format: bearer token, bodies, cents ↔ dollars, error mapping. */
class UnitClientTest {

  private static final String BASE = "http://localhost:9998";
  private static final UUID USER = UUID.fromString("11111111-2222-3333-4444-555555555555");

  private MockRestServiceServer server;
  private UnitClient client;

  @BeforeEach
  void setUp() {
    UnitProperties props =
        new UnitProperties(
            BASE, "test-token", Duration.ofSeconds(5), new BigDecimal("10000.00"), "812345673");
    RestClient.Builder builder = UnitClient.configure(RestClient.builder(), props);
    server = MockRestServiceServer.bindTo(builder).build();
    client = new UnitClient(builder.build(), new ObjectMapper(), true);
  }

  @Test
  void applicationUsesTheFakeIdentityAndReadsTheCustomer() {
    server
        .expect(requestTo(BASE + "/applications"))
        .andExpect(method(HttpMethod.POST))
        .andExpect(header("Authorization", "Bearer test-token"))
        .andExpect(content().contentType("application/vnd.api+json"))
        .andExpect(jsonPath("$.data.type").value("individualApplication"))
        .andExpect(jsonPath("$.data.attributes.ssn").value(SandboxIdentity.ssnDigits(USER)))
        .andExpect(jsonPath("$.data.attributes.fullName.first").value("Horizon"))
        .andExpect(jsonPath("$.data.attributes.address.country").value("US"))
        .andExpect(
            jsonPath("$.data.attributes.idempotencyKey").value("horizon-application-" + USER))
        .andRespond(
            withSuccess(
                """
                {"data":{"type":"individualApplication","id":"53",
                  "attributes":{"status":"Approved"},
                  "relationships":{"customer":{"data":{"type":"customer","id":"8"}}}}}
                """,
                UnitClient.JSON_API));

    UnitClient.Application app = client.createApplication(USER);

    server.verify();
    assertThat(app.approved()).isTrue();
    assertThat(app.customerId()).isEqualTo("8");
  }

  @Test
  void ssnNeverHitsTheSandboxRejectionNumbers() {
    for (int i = 0; i < 1000; i++) {
      String ssn = SandboxIdentity.ssnDigits(UUID.randomUUID());
      assertThat(ssn).matches("^7[0-9]{8}$");
    }
  }

  @Test
  void accountBalanceIsReadFromCentsAndOnlyTheLast4AreMasked() {
    server
        .expect(requestTo(BASE + "/accounts/10002"))
        .andRespond(
            withSuccess(
                """
                {"data":{"type":"depositAccount","id":"10002","attributes":{
                  "routingNumber":"812345678","accountNumber":"1000000002",
                  "balance":1000000,"available":999950,"status":"Open"}}}
                """,
                UnitClient.JSON_API));

    UnitClient.DepositAccount account = client.getAccount("10002");

    assertThat(account.available()).isEqualTo(new BigDecimal("9999.50"));
    assertThat(account.mask()).isEqualTo("0002");
    assertThat(account.routingNumber()).isEqualTo("812345678");
  }

  @Test
  void achPaymentSendsCentsShortDescriptionAndIdempotencyKey() {
    UUID key = UUID.randomUUID();
    server
        .expect(requestTo(BASE + "/payments"))
        .andExpect(method(HttpMethod.POST))
        .andExpect(jsonPath("$.data.type").value("achPayment"))
        .andExpect(jsonPath("$.data.attributes.amount").value(50025))
        .andExpect(jsonPath("$.data.attributes.direction").value("Credit"))
        .andExpect(jsonPath("$.data.attributes.description").value("Horizon"))
        .andExpect(jsonPath("$.data.attributes.idempotencyKey").value(key.toString()))
        .andExpect(jsonPath("$.data.attributes.counterparty.accountNumber").value("930123456"))
        .andExpect(jsonPath("$.data.relationships.account.data.id").value("10002"))
        .andRespond(
            withSuccess(
                """
                {"data":{"type":"achPayment","id":"77","attributes":{"status":"Pending"}}}
                """,
                UnitClient.JSON_API));

    UnitClient.Payment payment =
        client.sendAch(
            "10002",
            new BigDecimal("500.25"),
            new UnitClient.Counterparty("812345673", "930123456", "Horizon Practice"),
            key);

    server.verify();
    assertThat(payment.id()).isEqualTo("77");
    assertThat(payment.failed()).isFalse();
  }

  @Test
  void startingBalanceIsASandboxCredit() {
    server
        .expect(requestTo(BASE + "/sandbox/payments"))
        .andExpect(jsonPath("$.data.attributes.amount").value(1000000))
        .andExpect(jsonPath("$.data.attributes.direction").value("Credit"))
        .andExpect(jsonPath("$.data.relationships.account.data.type").value("depositAccount"))
        .andRespond(
            withSuccess(
                """
                {"data":{"type":"achPayment","id":"1","attributes":{"status":"Sent"}}}
                """,
                UnitClient.JSON_API));

    client.payInSandbox("10002", new BigDecimal("10000.00"));

    server.verify();
  }

  @Test
  void anErrorBecomesUnitExceptionWithItsStatus() {
    server
        .expect(requestTo(BASE + "/accounts/1"))
        .andRespond(
            withStatus(HttpStatus.UNAUTHORIZED)
                .contentType(UnitClient.JSON_API)
                .body(
                    """
                    {"errors":[{"status":"401","title":"Bearer token is invalid"}]}
                    """));

    assertThatThrownBy(() -> client.getAccount("1"))
        .isInstanceOf(UnitException.class)
        .hasMessageContaining("invalid")
        .satisfies(e -> assertThat(((UnitException) e).httpStatus()).isEqualTo(401));
  }

  @Test
  void aLiveBaseUrlStopsStartup() {
    assertThatThrownBy(
            () ->
                new UnitProperties(
                    "https://api.unit.co", "t", Duration.ofSeconds(5), BigDecimal.TEN, "812345673"))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("sandbox");
  }

  @Test
  void subCentAmountsAreRefused() {
    assertThatThrownBy(() -> UnitClient.cents(new BigDecimal("1.234")))
        .isInstanceOf(ArithmeticException.class);
    assertThat(UnitClient.cents(new BigDecimal("12"))).isEqualTo(1200L);
  }
}
