package com.group6.horizon.bank;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/**
 * The Unit sandbox calls Horizon makes (FR-02, FR-03): open a customer and a checking account, pay
 * in a starting balance, read the balance, and send ACH out to the Alpaca wallet. JSON:API bodies,
 * bearer org token. Unit counts money in integer cents; this class converts to and from dollars as
 * BigDecimal so nothing else sees cents.
 *
 * <p>Every failure becomes a {@link UnitException}; the services turn it into 502
 * BANK_PROVIDER_ERROR.
 */
@Component
public class UnitClient {

  static final MediaType JSON_API = MediaType.parseMediaType("application/vnd.api+json");

  /** {@code customerId} is null until Unit has approved the application. */
  public record Application(String id, String status, String customerId) {
    public boolean approved() {
      return "Approved".equals(status) && customerId != null;
    }

    public boolean denied() {
      return "Denied".equals(status) || "Canceled".equals(status);
    }
  }

  /**
   * A checking account. {@code accountNumber} is the full number: it is only passed on to Alpaca
   * for the ACH link, never stored or sent to the browser (NFR-04).
   */
  public record DepositAccount(
      String id, String routingNumber, String accountNumber, BigDecimal available, String status) {
    public String mask() {
      return accountNumber == null || accountNumber.length() <= 4
          ? accountNumber
          : accountNumber.substring(accountNumber.length() - 4);
    }
  }

  public record Payment(String id, String status) {
    public boolean failed() {
      return "Rejected".equals(status) || "Canceled".equals(status) || "Returned".equals(status);
    }
  }

  /** Where an outgoing ACH goes: the user's Alpaca brokerage account. */
  public record Counterparty(String routingNumber, String accountNumber, String name) {}

  /** A failed Unit call. {@code httpStatus} is 0 when Unit was not reached at all. */
  public static class UnitException extends RuntimeException {
    private final int httpStatus;

    UnitException(int httpStatus, String message, Throwable cause) {
      super(message, cause);
      this.httpStatus = httpStatus;
    }

    public int httpStatus() {
      return httpStatus;
    }
  }

  private final RestClient http;
  private final ObjectMapper json;
  private final boolean configured;

  @Autowired
  public UnitClient(RestClient.Builder builder, UnitProperties props, ObjectMapper objectMapper) {
    this(
        configure(builder.clone(), props).requestFactory(timeouts(props)).build(),
        objectMapper,
        props.configured());
  }

  /** For tests: a RestClient already bound to a mock server. */
  UnitClient(RestClient http, ObjectMapper objectMapper, boolean configured) {
    this.http = http;
    this.json = objectMapper;
    this.configured = configured;
  }

  static RestClient.Builder configure(RestClient.Builder builder, UnitProperties props) {
    RestClient.Builder b =
        builder
            .baseUrl(props.baseUrl())
            .defaultHeader(HttpHeaders.ACCEPT, JSON_API.toString())
            .defaultHeader(HttpHeaders.USER_AGENT, "horizon-practice-portal");
    if (props.configured()) {
      b = b.defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + props.apiToken());
    }
    return b;
  }

  private static SimpleClientHttpRequestFactory timeouts(UnitProperties props) {
    SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
    factory.setConnectTimeout(props.timeout());
    factory.setReadTimeout(props.timeout());
    return factory;
  }

  // ---------------------------------------------------------------- customer

  /**
   * An individual application for the made-up sandbox person ({@link SandboxIdentity}). The
   * idempotency key is fixed per user, so a retry returns the same application.
   */
  public Application createApplication(UUID userId) {
    Map<String, Object> attributes = new LinkedHashMap<>();
    attributes.put("ssn", SandboxIdentity.ssnDigits(userId));
    attributes.put(
        "fullName",
        Map.of("first", SandboxIdentity.GIVEN_NAME, "last", SandboxIdentity.FAMILY_NAME));
    attributes.put("dateOfBirth", SandboxIdentity.DATE_OF_BIRTH);
    attributes.put(
        "address",
        Map.of(
            "street", SandboxIdentity.STREET,
            "city", SandboxIdentity.CITY,
            "state", SandboxIdentity.STATE,
            "postalCode", SandboxIdentity.POSTAL_CODE,
            "country", "US"));
    attributes.put("email", SandboxIdentity.email(userId));
    attributes.put("phone", Map.of("countryCode", "1", "number", SandboxIdentity.PHONE_DIGITS));
    attributes.put("occupation", "ArchitectOrEngineer");
    attributes.put("idempotencyKey", "horizon-application-" + userId);
    return application(post("/applications", resource("individualApplication", attributes, null)));
  }

  public Application getApplication(String applicationId) {
    return application(get("/applications/{id}", applicationId));
  }

  /** Sandbox only: approves an application that Unit parked for review. */
  public Application approveInSandbox(String applicationId) {
    return application(
        post(
            "/sandbox/applications/" + applicationId + "/approve",
            resource("applicationApprove", Map.of("reason", "sandbox"), null)));
  }

  // ---------------------------------------------------------------- account

  public DepositAccount createCheckingAccount(String customerId, UUID userId) {
    Map<String, Object> attributes = new LinkedHashMap<>();
    attributes.put("depositProduct", "checking");
    attributes.put("tags", Map.of("app", "horizon"));
    attributes.put("idempotencyKey", "horizon-account-" + userId);
    Map<String, Object> relationships =
        Map.of("customer", Map.of("data", Map.of("type", "customer", "id", customerId)));
    return account(post("/accounts", resource("depositAccount", attributes, relationships)));
  }

  public DepositAccount getAccount(String accountId) {
    return account(get("/accounts/{id}", accountId));
  }

  /** Sandbox only: simulates an incoming ACH credit, giving the account practice money. */
  public void payInSandbox(String accountId, BigDecimal amount) {
    Map<String, Object> attributes = new LinkedHashMap<>();
    attributes.put("amount", cents(amount));
    attributes.put("direction", "Credit");
    attributes.put("description", "Horizon practice starting balance");
    post("/sandbox/payments", resource("achPayment", attributes, accountRef(accountId)));
  }

  // ---------------------------------------------------------------- payments

  /**
   * An outgoing ACH credit from the user's Unit account. Unit takes the money out of the account
   * straight away. The idempotency key makes a retry return the original payment.
   */
  public Payment sendAch(
      String accountId, BigDecimal amount, Counterparty to, UUID idempotencyKey) {
    Map<String, Object> attributes = new LinkedHashMap<>();
    attributes.put("amount", cents(amount));
    attributes.put("direction", "Credit");
    attributes.put(
        "counterparty",
        Map.of(
            "routingNumber", to.routingNumber(),
            "accountNumber", to.accountNumber(),
            "accountType", "Checking",
            "name", to.name()));
    attributes.put("description", "Horizon"); // Unit allows at most 10 characters
    attributes.put("idempotencyKey", idempotencyKey.toString());
    JsonNode data = post("/payments", resource("achPayment", attributes, accountRef(accountId)));
    return new Payment(
        data.path("id").asText(""), data.path("attributes").path("status").asText(""));
  }

  // ---------------------------------------------------------------- plumbing

  private static Map<String, Object> resource(
      String type, Map<String, Object> attributes, Map<String, Object> relationships) {
    Map<String, Object> data = new LinkedHashMap<>();
    data.put("type", type);
    data.put("attributes", attributes);
    if (relationships != null) {
      data.put("relationships", relationships);
    }
    return Map.of("data", data);
  }

  private static Map<String, Object> accountRef(String accountId) {
    return Map.of("account", Map.of("data", Map.of("type", "depositAccount", "id", accountId)));
  }

  private JsonNode post(String uri, Object body) {
    return send(http.post().uri(uri).contentType(JSON_API).body(body));
  }

  private JsonNode get(String uri, Object... vars) {
    return send(http.get().uri(uri, vars));
  }

  /** Returns the JSON:API {@code data} member. */
  private JsonNode send(RestClient.RequestHeadersSpec<?> request) {
    if (!configured) {
      throw new UnitException(0, "Unit sandbox token is not configured", null);
    }
    try {
      String body = request.retrieve().body(String.class);
      if (body == null || body.isBlank()) {
        throw new UnitException(0, "Empty Unit response", null);
      }
      JsonNode data = json.readTree(body).path("data");
      if (data.isMissingNode() || data.isNull()) {
        throw new UnitException(0, "Unit response has no data", null);
      }
      return data;
    } catch (RestClientResponseException e) {
      throw new UnitException(
          e.getStatusCode().value(),
          "Unit HTTP " + e.getStatusCode().value() + ": " + errorDetail(e),
          e);
    } catch (RestClientException | IOException e) {
      throw new UnitException(0, "Unit request failed: " + e.getMessage(), e);
    }
  }

  private String errorDetail(RestClientResponseException e) {
    try {
      JsonNode first = json.readTree(e.getResponseBodyAsString()).path("errors").path(0);
      return first.path("title").asText(first.path("detail").asText(""));
    } catch (IOException ignored) {
      return "";
    }
  }

  private static Application application(JsonNode data) {
    String customerId =
        data.path("relationships").path("customer").path("data").path("id").asText(null);
    return new Application(
        data.path("id").asText(""), data.path("attributes").path("status").asText(""), customerId);
  }

  private static DepositAccount account(JsonNode data) {
    JsonNode a = data.path("attributes");
    String id = data.path("id").asText("");
    if (id.isBlank()) {
      throw new UnitException(0, "Unit account response has no id", null);
    }
    return new DepositAccount(
        id,
        a.path("routingNumber").asText(null),
        a.path("accountNumber").asText(null),
        dollars(a.path("available").isMissingNode() ? a.path("balance") : a.path("available")),
        a.path("status").asText(""));
  }

  static long cents(BigDecimal dollars) {
    return dollars.setScale(2, RoundingMode.UNNECESSARY).movePointRight(2).longValueExact();
  }

  private static BigDecimal dollars(JsonNode cents) {
    return cents.isIntegralNumber()
        ? BigDecimal.valueOf(cents.longValue(), 2)
        : BigDecimal.ZERO.setScale(2);
  }
}
