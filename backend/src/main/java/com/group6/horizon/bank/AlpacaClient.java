package com.group6.horizon.bank;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectReader;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/**
 * The Alpaca Broker API sandbox calls Horizon makes (FR-02, FR-03): open a brokerage account with
 * crypto enabled, link it to the user's Unit account over ACH, deposit, and read cash. HTTP Basic
 * auth with the server's broker key; nothing here ever reaches the browser (NFR-04).
 *
 * <p>Money is read as BigDecimal from Alpaca's decimal strings, never through double. Every failure
 * becomes an {@link AlpacaException}; the services turn it into 502 BROKER_ERROR.
 */
@Component
public class AlpacaClient {

  /**
   * A brokerage account. {@code status} and {@code cryptoStatus} are Alpaca's own values. The
   * sandbox has been seen to leave {@code cryptoStatus} at APPROVED on an ACTIVE account, so only
   * {@code status} decides whether the account can be linked and funded.
   */
  public record Account(String id, String accountNumber, String status, String cryptoStatus) {
    public boolean active() {
      return "ACTIVE".equals(status);
    }

    public boolean rejected() {
      return "REJECTED".equals(status)
          || "SUBMISSION_FAILED".equals(status)
          || "ACCOUNT_CLOSED".equals(status);
    }
  }

  /**
   * The fixed sandbox identity a new account is opened with. Never the user's real details.
   *
   * @param signedAt when the customer and crypto agreements were accepted
   * @param ip the address they were accepted from
   */
  public record NewAccount(
      String email,
      String givenName,
      String familyName,
      String dateOfBirth,
      String taxId,
      String phone,
      String street,
      String city,
      String state,
      String postalCode,
      Instant signedAt,
      String ip) {}

  public record AchRelationship(String id, String status) {
    public boolean approved() {
      return "APPROVED".equals(status);
    }

    public boolean usable() {
      return !"REJECTED".equals(status) && !"CANCEL_REQUESTED".equals(status);
    }
  }

  public record Transfer(String id, String status, BigDecimal amount) {
    public boolean complete() {
      return "COMPLETE".equals(status);
    }

    public boolean failed() {
      return "REJECTED".equals(status) || "CANCELED".equals(status) || "RETURNED".equals(status);
    }
  }

  /**
   * A cash journal (JNLC) from the firm account. {@code executed} means the balance is updated
   * (JNLC v2 adds {@code activity_created} after it). In the sandbox, amounts under the firm's
   * limit execute at once; larger ones wait as {@code pending} until end of day.
   */
  public record Journal(String id, String status, BigDecimal amount) {
    public boolean complete() {
      return "executed".equals(status) || "activity_created".equals(status);
    }

    public boolean failed() {
      return switch (status) {
        case "rejected", "canceled", "refused", "deleted", "correct" -> true;
        default -> false;
      };
    }
  }

  /**
   * Cash and what can be spent on crypto. Crypto orders are checked against
   * non_marginable_buying_power, so that is the buying power the wallet shows.
   */
  public record TradingAccount(BigDecimal cash, BigDecimal buyingPower) {}

  /** A failed Alpaca call. {@code httpStatus} is 0 when Alpaca was not reached at all. */
  public static class AlpacaException extends RuntimeException {
    private final int httpStatus;

    AlpacaException(int httpStatus, String message, Throwable cause) {
      super(message, cause);
      this.httpStatus = httpStatus;
    }

    public int httpStatus() {
      return httpStatus;
    }
  }

  private final RestClient http;
  private final ObjectReader json;
  private final boolean configured;

  @Autowired
  public AlpacaClient(
      RestClient.Builder builder, AlpacaProperties props, ObjectMapper objectMapper) {
    this(
        configure(builder.clone(), props).requestFactory(timeouts(props)).build(),
        objectMapper,
        props.configured());
  }

  /** For tests: a RestClient already bound to a mock server. */
  AlpacaClient(RestClient http, ObjectMapper objectMapper, boolean configured) {
    this.http = http;
    this.json = objectMapper.reader().with(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
    this.configured = configured;
  }

  static RestClient.Builder configure(RestClient.Builder builder, AlpacaProperties props) {
    RestClient.Builder b =
        builder
            .baseUrl(props.baseUrl())
            .defaultHeader(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
            .defaultHeader(HttpHeaders.USER_AGENT, "horizon-practice-portal");
    if (props.configured()) {
      String basic = props.key() + ":" + props.secret();
      b =
          b.defaultHeader(
              HttpHeaders.AUTHORIZATION,
              "Basic "
                  + Base64.getEncoder().encodeToString(basic.getBytes(StandardCharsets.UTF_8)));
    }
    return b;
  }

  private static SimpleClientHttpRequestFactory timeouts(AlpacaProperties props) {
    SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
    factory.setConnectTimeout(props.timeout());
    factory.setReadTimeout(props.timeout());
    return factory;
  }

  // ---------------------------------------------------------------- accounts

  /** {@code POST /v1/accounts} with crypto enabled and the crypto agreement signed. */
  public Account createAccount(NewAccount a) {
    String signedAt = a.signedAt().toString();
    Map<String, Object> body = new LinkedHashMap<>();
    body.put(
        "contact",
        Map.of(
            "email_address", a.email(),
            "phone_number", a.phone(),
            "street_address", List.of(a.street()),
            "city", a.city(),
            "state", a.state(),
            "postal_code", a.postalCode(),
            "country", "USA"));
    Map<String, Object> identity = new LinkedHashMap<>();
    identity.put("given_name", a.givenName());
    identity.put("family_name", a.familyName());
    identity.put("date_of_birth", a.dateOfBirth());
    identity.put("tax_id", a.taxId());
    identity.put("tax_id_type", "USA_SSN");
    identity.put("country_of_citizenship", "USA");
    identity.put("country_of_birth", "USA");
    identity.put("country_of_tax_residence", "USA");
    identity.put("funding_source", List.of("employment_income"));
    body.put("identity", identity);
    body.put(
        "disclosures",
        Map.of(
            "is_control_person", false,
            "is_affiliated_exchange_or_finra", false,
            "is_politically_exposed", false,
            "immediate_family_exposed", false));
    body.put(
        "agreements",
        List.of(
            agreement("customer_agreement", signedAt, a.ip()),
            agreement("crypto_agreement", signedAt, a.ip())));
    body.put("enabled_assets", List.of("us_equity", "crypto"));
    return account(send(http.post().uri("/v1/accounts").body(body)));
  }

  /**
   * Finds an account by its contact email. Used to resume after a crash between Alpaca opening the
   * account and Horizon saving its id (a second create would get 409 for the same email).
   */
  public Optional<Account> findAccountByEmail(String email) {
    JsonNode root = send(http.get().uri("/v1/accounts?query={email}", email));
    for (JsonNode n : root) {
      if (email.equalsIgnoreCase(n.path("contact").path("email_address").asText(""))) {
        return Optional.of(account(n));
      }
    }
    return Optional.empty();
  }

  public Account getAccount(String accountId) {
    return account(send(http.get().uri("/v1/accounts/{id}", accountId)));
  }

  // ---------------------------------------------------------------- ACH

  /** Links the Unit checking account to the brokerage account. */
  public AchRelationship createAchRelationship(
      String accountId, String ownerName, String bankAccountNumber, String routingNumber) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("account_owner_name", ownerName);
    body.put("bank_account_type", "CHECKING");
    body.put("bank_account_number", bankAccountNumber);
    body.put("bank_routing_number", routingNumber);
    body.put("nickname", "Unit Sandbox Bank");
    JsonNode n = send(http.post().uri("/v1/accounts/{id}/ach_relationships", accountId).body(body));
    return relationship(n);
  }

  public List<AchRelationship> listAchRelationships(String accountId) {
    return list(
        send(http.get().uri("/v1/accounts/{id}/ach_relationships", accountId)),
        AlpacaClient::relationship);
  }

  // ---------------------------------------------------------------- transfers

  /**
   * An incoming ACH deposit. The idempotency key makes a retry safe: Alpaca returns the original
   * transfer instead of making a second one.
   */
  public Transfer createAchDeposit(
      String accountId, String relationshipId, BigDecimal amount, UUID idempotencyKey) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("transfer_type", "ach");
    body.put("relationship_id", relationshipId);
    body.put("amount", amount.setScale(2, RoundingMode.UNNECESSARY).toPlainString());
    body.put("direction", "INCOMING");
    return transfer(
        send(
            http.post()
                .uri("/v1/accounts/{id}/transfers", accountId)
                .header("Idempotency-Key", idempotencyKey.toString())
                .body(body)));
  }

  public Optional<Transfer> findTransfer(String accountId, String transferId) {
    return list(
            send(http.get().uri("/v1/accounts/{id}/transfers?direction=INCOMING", accountId)),
            AlpacaClient::transfer)
        .stream()
        .filter(t -> transferId.equals(t.id()))
        .findFirst();
  }

  // ---------------------------------------------------------------- journals

  /**
   * {@code POST /v1/journals}: moves practice cash from the firm account into the user's account.
   * The idempotency key makes a retry safe: Alpaca returns the original journal for the same key
   * and body, and 422 for the same key with a different body.
   */
  public Journal createCashJournal(
      String fromAccountId, String toAccountId, BigDecimal amount, UUID idempotencyKey) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("entry_type", "JNLC");
    body.put("from_account", fromAccountId);
    body.put("to_account", toAccountId);
    body.put("amount", amount.setScale(2, RoundingMode.UNNECESSARY).toPlainString());
    body.put("description", "Horizon practice wallet deposit " + idempotencyKey);
    return journal(
        send(
            http.post()
                .uri("/v1/journals")
                .header("Idempotency-Key", idempotencyKey.toString())
                .body(body)));
  }

  public Journal getJournal(String journalId) {
    return journal(send(http.get().uri("/v1/journals/{id}", journalId)));
  }

  // ---------------------------------------------------------------- balances

  public TradingAccount getTradingAccount(String accountId) {
    JsonNode n = send(http.get().uri("/v1/trading/accounts/{id}/account", accountId));
    BigDecimal cash = decimal(n, "cash");
    BigDecimal buyingPower = decimal(n, "non_marginable_buying_power");
    if (buyingPower == null) {
      buyingPower = decimal(n, "buying_power");
    }
    if (cash == null || buyingPower == null) {
      throw new AlpacaException(0, "Alpaca trading account has no cash or buying power", null);
    }
    return new TradingAccount(cash, buyingPower);
  }

  // ---------------------------------------------------------------- plumbing

  private JsonNode send(RestClient.RequestHeadersSpec<?> request) {
    if (!configured) {
      throw new AlpacaException(0, "Alpaca sandbox keys are not configured", null);
    }
    try {
      String body = request.retrieve().body(String.class);
      if (body == null || body.isBlank()) {
        throw new AlpacaException(0, "Empty Alpaca response", null);
      }
      return json.readTree(body);
    } catch (RestClientResponseException e) {
      throw new AlpacaException(
          e.getStatusCode().value(),
          "Alpaca HTTP " + e.getStatusCode().value() + ": " + errorMessage(e),
          e);
    } catch (RestClientException | IOException e) {
      throw new AlpacaException(0, "Alpaca request failed: " + e.getMessage(), e);
    }
  }

  private String errorMessage(RestClientResponseException e) {
    try {
      return json.readTree(e.getResponseBodyAsString()).path("message").asText("");
    } catch (IOException ignored) {
      return "";
    }
  }

  private static Map<String, Object> agreement(String name, String signedAt, String ip) {
    return Map.of("agreement", name, "signed_at", signedAt, "ip_address", ip);
  }

  private static Account account(JsonNode n) {
    String id = n.path("id").asText(null);
    if (id == null || id.isBlank()) {
      throw new AlpacaException(0, "Alpaca account response has no id", null);
    }
    return new Account(
        id,
        n.path("account_number").asText(null),
        n.path("status").asText(""),
        n.path("crypto_status").asText(null));
  }

  private static AchRelationship relationship(JsonNode n) {
    return new AchRelationship(n.path("id").asText(""), n.path("status").asText(""));
  }

  private static Transfer transfer(JsonNode n) {
    return new Transfer(n.path("id").asText(""), n.path("status").asText(""), decimal(n, "amount"));
  }

  private static Journal journal(JsonNode n) {
    String id = n.path("id").asText(null);
    if (id == null || id.isBlank()) {
      throw new AlpacaException(0, "Alpaca journal response has no id", null);
    }
    return new Journal(
        id, n.path("status").asText("").toLowerCase(Locale.ROOT), decimal(n, "net_amount"));
  }

  private static <T> List<T> list(JsonNode root, Function<JsonNode, T> map) {
    if (!root.isArray()) {
      throw new AlpacaException(0, "Expected a JSON array from Alpaca", null);
    }
    List<T> out = new ArrayList<>();
    root.forEach(n -> out.add(map.apply(n)));
    return out;
  }

  /** Alpaca sends money as decimal strings ("24861.91"); numbers are accepted too. */
  private static BigDecimal decimal(JsonNode n, String field) {
    JsonNode v = n.get(field);
    if (v == null || v.isNull()) {
      return null;
    }
    if (v.isNumber()) {
      return v.decimalValue();
    }
    try {
      return new BigDecimal(v.asText());
    } catch (NumberFormatException e) {
      return null;
    }
  }
}
