package com.group6.horizon;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.group6.horizon.auth.CookieService;
import com.group6.horizon.mail.RecordingEmailSender;
import jakarta.servlet.http.Cookie;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * T20 security pass: every API endpoint against the session, CSRF and role rules (NFR-01 to NFR-03,
 * NFR-09; TC003, TC004, TC028). {@link #ENDPOINTS} lists them all, and {@link
 * #everyEndpointIsInTheMatrix} fails when a new endpoint is added without an entry here, so no
 * endpoint can skip these checks. Cross-user (IDOR) checks live with each feature's tests; see
 * docs/testing/security-review.md for the full list.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, RecordingEmailSender.Config.class})
class EndpointSecurityIntegrationTest {

  enum Access {
    /** No session needed. */
    PUBLIC,
    /** Any signed-in user. */
    SESSION,
    /** Signed-in ADMIN only (FR-12). */
    ADMIN
  }

  /** One endpoint: the pattern as Spring maps it, and a concrete path to call. */
  record Endpoint(HttpMethod method, String pattern, Access access) {

    String path() {
      return pattern
          .replace("{symbol}", "BTC")
          .replace("{tradeId}", UUID.randomUUID().toString())
          .replace("{conversionId}", UUID.randomUUID().toString());
    }

    boolean changesState() {
      return method != HttpMethod.GET;
    }

    @Override
    public String toString() {
      return method + " " + pattern;
    }
  }

  private static Endpoint e(String method, String pattern, Access access) {
    return new Endpoint(HttpMethod.valueOf(method), pattern, access);
  }

  static final List<Endpoint> ENDPOINTS =
      List.of(
          e("GET", "/api/v1/health", Access.PUBLIC),
          e("GET", "/api/v1/auth/csrf", Access.PUBLIC),
          e("POST", "/api/v1/auth/register", Access.PUBLIC),
          e("POST", "/api/v1/auth/login", Access.PUBLIC),
          // Authenticated by the refresh cookie, not the access token (NFR-03)
          e("POST", "/api/v1/auth/refresh", Access.PUBLIC),
          e("POST", "/api/v1/auth/logout", Access.PUBLIC),
          // The emailed token authenticates these (FR-01, F4)
          e("POST", "/api/v1/auth/verify-email", Access.PUBLIC),
          e("POST", "/api/v1/auth/password/forgot", Access.PUBLIC),
          e("POST", "/api/v1/auth/password/reset", Access.PUBLIC),
          e("POST", "/api/v1/auth/verify-email/resend", Access.SESSION),
          e("GET", "/api/v1/auth/me", Access.SESSION),
          e("PATCH", "/api/v1/auth/me", Access.SESSION),
          e("POST", "/api/v1/auth/me/tour", Access.SESSION),
          e("POST", "/api/v1/auth/password", Access.SESSION),
          e("POST", "/api/v1/auth/logout-all", Access.SESSION),
          e("GET", "/api/v1/bank/accounts", Access.SESSION),
          e("POST", "/api/v1/bank/accounts", Access.SESSION),
          e("GET", "/api/v1/wallet", Access.SESSION),
          e("POST", "/api/v1/wallet/deposits", Access.SESSION),
          e("GET", "/api/v1/market/fx", Access.SESSION),
          e("GET", "/api/v1/market/assets", Access.SESSION),
          e("GET", "/api/v1/market/assets/{symbol}", Access.SESSION),
          e("GET", "/api/v1/market/assets/{symbol}/ohlc", Access.SESSION),
          e("GET", "/api/v1/market/assets/{symbol}/series", Access.SESSION),
          e("POST", "/api/v1/trades/preview", Access.SESSION),
          e("POST", "/api/v1/trades", Access.SESSION),
          e("GET", "/api/v1/trades", Access.SESSION),
          e("GET", "/api/v1/trades/{tradeId}", Access.SESSION),
          e("POST", "/api/v1/trades/convert/preview", Access.SESSION),
          e("POST", "/api/v1/trades/convert", Access.SESSION),
          e("GET", "/api/v1/trades/conversions/{conversionId}", Access.SESSION),
          e("GET", "/api/v1/portfolio", Access.SESSION),
          e("GET", "/api/v1/portfolio/history", Access.SESSION),
          e("GET", "/api/v1/watchlist", Access.SESSION),
          e("PUT", "/api/v1/watchlist/{symbol}", Access.SESSION),
          e("DELETE", "/api/v1/watchlist/{symbol}", Access.SESSION),
          e("GET", "/api/v1/admin/audit", Access.ADMIN),
          e("GET", "/api/v1/admin/demo", Access.ADMIN),
          e("POST", "/api/v1/admin/demo/reset", Access.ADMIN));

  @Autowired private MockMvc mvc;
  @Autowired private JdbcTemplate jdbc;

  @Autowired
  @Qualifier("requestMappingHandlerMapping")
  private RequestMappingHandlerMapping mappings;

  private Cookie trader;

  @DynamicPropertySource
  static void authKey(DynamicPropertyRegistry registry) {
    TestAuthKey.register(registry);
  }

  @BeforeEach
  void setUp() throws Exception {
    jdbc.execute(
        "TRUNCATE audit_log, refresh_sessions, email_verification_tokens, users"
            + " RESTART IDENTITY CASCADE");
    trader = signUp("trader@example.com");
  }

  static Stream<Endpoint> signedInOnly() {
    return ENDPOINTS.stream().filter(e -> e.access() != Access.PUBLIC);
  }

  static Stream<Endpoint> stateChanging() {
    return ENDPOINTS.stream().filter(Endpoint::changesState);
  }

  static Stream<Endpoint> adminOnly() {
    return ENDPOINTS.stream().filter(e -> e.access() == Access.ADMIN);
  }

  // ---------------------------------------------------------------- coverage

  @Test
  void everyEndpointIsInTheMatrix() {
    Set<String> mapped =
        mappings.getHandlerMethods().keySet().stream()
            .flatMap(
                info ->
                    info.getPatternValues().stream()
                        .filter(p -> p.startsWith("/api/"))
                        .flatMap(
                            p ->
                                info.getMethodsCondition().getMethods().stream()
                                    .map(m -> m.name() + " " + p)))
            .collect(Collectors.toCollection(TreeSet::new));
    Set<String> listed =
        ENDPOINTS.stream().map(Endpoint::toString).collect(Collectors.toCollection(TreeSet::new));
    // A new endpoint must be added to ENDPOINTS (and docs/testing/security-review.md)
    assertThat(listed).isEqualTo(mapped);
  }

  // ---------------------------------------------------------------- session (TC003)

  @ParameterizedTest(name = "{0}")
  @MethodSource("signedInOnly")
  void withoutASessionItIs401(Endpoint endpoint) throws Exception {
    // With a valid CSRF token, so only the missing session can refuse it
    mvc.perform(
            request(endpoint.method(), endpoint.path())
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("signedInOnly")
  void aForgedSessionIs401(Endpoint endpoint) throws Exception {
    String sub = userId("trader@example.com").toString();
    for (String token :
        List.of(
            unsigned(sub, "ADMIN"),
            signedWithAnotherKey(sub, "ADMIN"),
            "not-a-jwt",
            signedWithAnotherKey(sub, "TRADER").replaceFirst("\\.[^.]*$", "."))) {
      mvc.perform(
              request(endpoint.method(), endpoint.path())
                  .with(csrf())
                  .cookie(new Cookie(CookieService.ACCESS_COOKIE, token))
                  .contentType(MediaType.APPLICATION_JSON)
                  .content("{}"))
          .andExpect(status().isUnauthorized());
    }
  }

  // ---------------------------------------------------------------- CSRF (TC004)

  @ParameterizedTest(name = "{0}")
  @MethodSource("stateChanging")
  void withoutACsrfTokenItIs403AndNothingHappens(Endpoint endpoint) throws Exception {
    long auditRowsBefore = auditRows("CSRF_REJECTED");
    for (var csrfToken : List.of("none", "invalid")) {
      var call =
          request(endpoint.method(), endpoint.path())
              .cookie(trader)
              .contentType(MediaType.APPLICATION_JSON)
              .content("{}");
      if (csrfToken.equals("invalid")) {
        call = call.with(csrf().useInvalidToken());
      }
      mvc.perform(call)
          .andExpect(status().isForbidden())
          .andExpect(jsonPath("$.code").value("CSRF_INVALID"));
    }
    // Both refusals are audited (NFR-09); the session still works afterwards
    assertThat(auditRows("CSRF_REJECTED")).isEqualTo(auditRowsBefore + 2);
    mvc.perform(get("/api/v1/auth/me").cookie(trader)).andExpect(status().isOk());
  }

  // ---------------------------------------------------------------- roles (TC028)

  @ParameterizedTest(name = "{0}")
  @MethodSource("adminOnly")
  void aTraderGets403(Endpoint endpoint) throws Exception {
    mvc.perform(
            request(endpoint.method(), endpoint.path())
                .with(csrf())
                .cookie(trader)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("FORBIDDEN"));
  }

  @Test
  void aForgedAdminRoleIsNotAccepted() throws Exception {
    // The role comes only from a token the server signed; a self-made ADMIN token is refused
    String sub = userId("trader@example.com").toString();
    mvc.perform(
            get("/api/v1/admin/audit")
                .cookie(new Cookie(CookieService.ACCESS_COOKIE, unsigned(sub, "ADMIN"))))
        .andExpect(status().isUnauthorized());
    mvc.perform(
            get("/api/v1/admin/audit")
                .cookie(
                    new Cookie(CookieService.ACCESS_COOKIE, signedWithAnotherKey(sub, "ADMIN"))))
        .andExpect(status().isUnauthorized());
  }

  // ---------------------------------------------------------------- helpers

  private long auditRows(String event) {
    Long n =
        jdbc.queryForObject(
            "SELECT count(*) FROM audit_log WHERE event_type = ?", Long.class, event);
    return n == null ? 0 : n;
  }

  private UUID userId(String email) {
    return jdbc.queryForObject("SELECT id FROM users WHERE email = ?", UUID.class, email);
  }

  private Cookie signUp(String email) throws Exception {
    MvcResult result =
        mvc.perform(
                post("/api/v1/auth/register")
                    .with(csrf())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {"email": "%s", "password": "correct-horse-battery", "displayName": "Ada"}
                        """
                            .formatted(email)))
            .andExpect(status().isCreated())
            .andReturn();
    return result.getResponse().getCookie(CookieService.ACCESS_COOKIE);
  }

  private static String claims(String sub, String role) {
    long now = Instant.now().getEpochSecond();
    return b64(
        """
        {"sub":"%s","role":"%s","iat":%d,"exp":%d}"""
            .formatted(sub, role, now, now + 600));
  }

  /** {@code alg: none}, no signature: must never be accepted. */
  private static String unsigned(String sub, String role) {
    return b64("{\"alg\":\"none\",\"typ\":\"JWT\"}") + "." + claims(sub, role) + ".";
  }

  /** A well-formed HS256 token signed with a key the server does not have. */
  private static String signedWithAnotherKey(String sub, String role) {
    try {
      String body = b64("{\"alg\":\"HS256\",\"typ\":\"JWT\"}") + "." + claims(sub, role);
      byte[] key = new byte[48];
      new SecureRandom().nextBytes(key);
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(new SecretKeySpec(key, "HmacSHA256"));
      return body
          + "."
          + Base64.getUrlEncoder()
              .withoutPadding()
              .encodeToString(mac.doFinal(body.getBytes(StandardCharsets.US_ASCII)));
    } catch (java.security.GeneralSecurityException ex) {
      throw new IllegalStateException(ex);
    }
  }

  private static String b64(String json) {
    return Base64.getUrlEncoder()
        .withoutPadding()
        .encodeToString(json.getBytes(StandardCharsets.UTF_8));
  }
}
