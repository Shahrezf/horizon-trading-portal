package com.group6.horizon.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.group6.horizon.TestAuthKey;
import com.group6.horizon.TestcontainersConfiguration;
import com.group6.horizon.Together;
import com.group6.horizon.audit.AuditEvent;
import com.group6.horizon.audit.AuditLogRepository;
import com.group6.horizon.mail.RecordingEmailSender;
import jakarta.servlet.http.Cookie;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/** The auth loop end to end against Postgres: FR-01, NFR-01 to NFR-03, TC001 to TC006. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, RecordingEmailSender.Config.class})
class AuthIntegrationTest {

  private static final String PASSWORD = "correct-horse-battery";

  @Autowired private MockMvc mvc;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private RefreshSessionRepository sessions;
  @Autowired private AuditLogRepository auditLog;
  @Autowired private JwtEncoder jwtEncoder;

  @DynamicPropertySource
  static void authKey(DynamicPropertyRegistry registry) {
    TestAuthKey.register(registry);
  }

  @BeforeEach
  void cleanDatabase() {
    jdbc.execute("TRUNCATE audit_log, refresh_sessions, users RESTART IDENTITY CASCADE");
  }

  // ---------------------------------------------------------------- register / login

  @Test
  void registerWithBlankPasswordShowsPasswordIsRequired() throws Exception {
    // TC001
    mvc.perform(
            post("/api/v1/auth/register")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(registerJson("ada@example.com", "", "Ada")))
        .andExpect(status().isBadRequest())
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
        .andExpect(jsonPath("$.fieldErrors.password").value("Password is required."));
  }

  @Test
  void registerSignsInAndMeReturnsTheUser() throws Exception {
    // TC002
    MvcResult registered = register("Ada@Example.com");
    assertThat(registered.getResponse().getContentAsString()).contains("ada@example.com");

    mvc.perform(get("/api/v1/auth/me").cookie(accessCookie(registered)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.email").value("ada@example.com"))
        .andExpect(jsonPath("$.displayName").value("Ada"))
        .andExpect(jsonPath("$.role").value("TRADER"))
        .andExpect(jsonPath("$.emailVerified").value(false))
        .andExpect(jsonPath("$.onboarding.complete").value(false));
  }

  @Test
  void registeringTheSameEmailTwiceIsRejected() throws Exception {
    register("ada@example.com");
    mvc.perform(
            post("/api/v1/auth/register")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(registerJson("ADA@example.com", PASSWORD, "Ada again")))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("EMAIL_TAKEN"));
  }

  @Test
  void loginSetsHttpOnlyCookies() throws Exception {
    // NFR-01
    register("ada@example.com");
    mvc.perform(
            post("/api/v1/auth/login")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(loginJson("ADA@example.com", PASSWORD)))
        .andExpect(status().isOk())
        .andExpect(cookie().httpOnly("hz_access", true))
        .andExpect(cookie().path("hz_access", "/"))
        .andExpect(cookie().sameSite("hz_access", "Lax"))
        .andExpect(cookie().maxAge("hz_access", 900))
        .andExpect(cookie().httpOnly("hz_refresh", true))
        .andExpect(cookie().path("hz_refresh", "/api/v1/auth"))
        .andExpect(cookie().sameSite("hz_refresh", "Lax"));
  }

  @Test
  void wrongPasswordIsRejectedAndAudited() throws Exception {
    register("ada@example.com");
    mvc.perform(
            post("/api/v1/auth/login")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(loginJson("ada@example.com", "not-the-password")))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"))
        .andExpect(cookie().doesNotExist("hz_access"));

    assertThat(auditLog.findByEventType(AuditEvent.LOGIN_FAILED)).hasSize(1);
  }

  // ---------------------------------------------------------------- access token

  @Test
  void meWithoutOrWithTamperedCookieIsUnauthenticated() throws Exception {
    // TC003
    mvc.perform(get("/api/v1/auth/me"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

    String token = accessCookie(register("ada@example.com")).getValue();
    String tampered = token.substring(0, token.length() - 2) + "xx";
    mvc.perform(get("/api/v1/auth/me").cookie(new Cookie("hz_access", tampered)))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
  }

  @Test
  void expiredAccessTokenIsRejected() throws Exception {
    register("ada@example.com");
    mvc.perform(get("/api/v1/auth/me").cookie(new Cookie("hz_access", expiredAccessToken())))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void refreshWorksWhileTheAccessCookieIsExpired() throws Exception {
    // The resolver ignores hz_access on auth endpoints, so a stale one cannot block refresh
    MvcResult registered = register("ada@example.com");
    mvc.perform(
            post("/api/v1/auth/refresh")
                .with(csrf())
                .cookie(new Cookie("hz_access", expiredAccessToken()), refreshCookie(registered)))
        .andExpect(status().isNoContent())
        .andExpect(cookie().exists("hz_access"))
        .andExpect(cookie().exists("hz_refresh"));
  }

  // ---------------------------------------------------------------- CSRF

  @Test
  void stateChangeWithoutCsrfIsRejectedAndAudited() throws Exception {
    // TC004
    mvc.perform(
            post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(loginJson("ada@example.com", PASSWORD)))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("CSRF_INVALID"));

    assertThat(auditLog.findByEventType(AuditEvent.CSRF_REJECTED)).hasSize(1);
  }

  @Test
  void signedInStateChangeWithoutCsrfIsRejected() throws Exception {
    // NFR-02, TC004: the access cookie is sent by the browser on its own, so a signed-in POST
    // needs the CSRF token too. The resource server used to skip CSRF when a token was present.
    Cookie access = accessCookie(register("ada@example.com"));

    mvc.perform(post("/api/v1/auth/verify-email/resend").cookie(access))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("CSRF_INVALID"));
    assertThat(auditLog.findByEventType(AuditEvent.CSRF_REJECTED)).hasSize(1);

    int withToken =
        mvc.perform(post("/api/v1/auth/verify-email/resend").with(csrf()).cookie(access))
            .andReturn()
            .getResponse()
            .getStatus();
    assertThat(withToken).isNotEqualTo(403);
  }

  @Test
  void authenticatedRequestKeepsTheCsrfCookie() throws Exception {
    // NFR-02: a signed-in GET must not delete XSRF-TOKEN, or the next POST fails CSRF
    MvcResult registered = register("ada@example.com");
    mvc.perform(
            get("/api/v1/auth/me")
                .cookie(accessCookie(registered), new Cookie("XSRF-TOKEN", "existing-token")))
        .andExpect(status().isOk())
        .andExpect(cookie().doesNotExist("XSRF-TOKEN"));
  }

  // ---------------------------------------------------------------- refresh rotation

  @Test
  void refreshRotatesTheTokenInTheSameFamily() throws Exception {
    MvcResult registered = register("ada@example.com");
    Cookie first = refreshCookie(registered);

    MvcResult refreshed =
        mvc.perform(post("/api/v1/auth/refresh").with(csrf()).cookie(first))
            .andExpect(status().isNoContent())
            .andReturn();
    Cookie second = refreshCookie(refreshed);
    assertThat(second.getValue()).isNotEqualTo(first.getValue());

    RefreshSession spent = storedSession(first);
    RefreshSession current = storedSession(second);
    assertThat(spent.getUsedAt()).isNotNull();
    assertThat(spent.getReplacedBy()).isEqualTo(current.getId());
    assertThat(current.getFamilyId()).isEqualTo(spent.getFamilyId());
    assertThat(current.getTokenHash()).hasSize(64).isNotEqualTo(second.getValue());

    mvc.perform(get("/api/v1/auth/me").cookie(accessCookie(refreshed))).andExpect(status().isOk());
  }

  @Test
  void reusingARotatedRefreshTokenRevokesTheWholeFamily() throws Exception {
    // TC005
    MvcResult registered = register("ada@example.com");
    Cookie first = refreshCookie(registered);
    MvcResult refreshed =
        mvc.perform(post("/api/v1/auth/refresh").with(csrf()).cookie(first))
            .andExpect(status().isNoContent())
            .andReturn();
    Cookie second = refreshCookie(refreshed);

    mvc.perform(post("/api/v1/auth/refresh").with(csrf()).cookie(first))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("SESSION_REVOKED"))
        .andExpect(cookie().maxAge("hz_access", 0))
        .andExpect(cookie().maxAge("hz_refresh", 0));

    UUID familyId = storedSession(first).getFamilyId();
    List<RefreshSession> family = sessions.findByFamilyId(familyId);
    assertThat(family).hasSize(2).allSatisfy(s -> assertThat(s.getRevokedAt()).isNotNull());
    assertThat(auditLog.findByEventType(AuditEvent.REFRESH_REUSE)).hasSize(1);

    // The newer token died with its family
    mvc.perform(post("/api/v1/auth/refresh").with(csrf()).cookie(second))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void theSameRefreshTokenSentFromTwoPlacesAtOnceRotatesOnce() throws Exception {
    // T20: a stolen refresh token raced against the real one. The row lock lets one rotation
    // through; every other call sees a used token, so the family is revoked (TC005)
    Cookie token = refreshCookie(register("ada@example.com"));
    List<Object> statuses =
        Together.times(
            5,
            () ->
                mvc.perform(post("/api/v1/auth/refresh").with(csrf()).cookie(token))
                    .andReturn()
                    .getResponse()
                    .getStatus());

    assertThat(statuses).filteredOn(s -> s.equals(204)).hasSizeLessThanOrEqualTo(1);
    assertThat(statuses).filteredOn(s -> s.equals(401)).hasSizeGreaterThanOrEqualTo(4);
    List<RefreshSession> family = sessions.findByFamilyId(storedSession(token).getFamilyId());
    assertThat(family).allSatisfy(s -> assertThat(s.getRevokedAt()).isNotNull());
  }

  @Test
  void registeringTheSameEmailAtOnceMakesOneAccount() throws Exception {
    List<Object> statuses =
        Together.times(
            5,
            () ->
                mvc.perform(
                        post("/api/v1/auth/register")
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(registerJson("race@example.com", PASSWORD, "Ada")))
                    .andReturn()
                    .getResponse()
                    .getStatus());

    assertThat(statuses).containsOnly(201, 409);
    assertThat(statuses).filteredOn(s -> s.equals(201)).hasSize(1);
    assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM users WHERE email = 'race@example.com'", Integer.class))
        .isEqualTo(1);
  }

  @Test
  void refreshWithoutACookieIsUnauthenticated() throws Exception {
    mvc.perform(post("/api/v1/auth/refresh").with(csrf()))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
  }

  // ---------------------------------------------------------------- logout

  @Test
  void logoutClearsCookiesAndRevokesTheSession() throws Exception {
    // TC006
    MvcResult registered = register("ada@example.com");
    Cookie refresh = refreshCookie(registered);

    mvc.perform(post("/api/v1/auth/logout").with(csrf()).cookie(refresh))
        .andExpect(status().isNoContent())
        .andExpect(cookie().maxAge("hz_access", 0))
        .andExpect(cookie().maxAge("hz_refresh", 0))
        .andExpect(cookie().path("hz_refresh", "/api/v1/auth"));
    assertThat(auditLog.findByEventType(AuditEvent.LOGOUT)).hasSize(1);

    mvc.perform(post("/api/v1/auth/refresh").with(csrf()).cookie(refresh))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void logoutWhenAlreadySignedOutIsHarmless() throws Exception {
    mvc.perform(post("/api/v1/auth/logout").with(csrf())).andExpect(status().isNoContent());
  }

  // ---------------------------------------------------------------- helpers

  private MvcResult register(String email) throws Exception {
    return mvc.perform(
            post("/api/v1/auth/register")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(registerJson(email, PASSWORD, "Ada")))
        .andExpect(status().isCreated())
        .andReturn();
  }

  /** Plain read; the repository's locking lookup needs a transaction. */
  private RefreshSession storedSession(Cookie refreshCookie) {
    String hash = TokenService.hash(refreshCookie.getValue());
    return sessions.findAll().stream()
        .filter(s -> s.getTokenHash().equals(hash))
        .findFirst()
        .orElseThrow();
  }

  private static Cookie accessCookie(MvcResult result) {
    return result.getResponse().getCookie(CookieService.ACCESS_COOKIE);
  }

  private static Cookie refreshCookie(MvcResult result) {
    return result.getResponse().getCookie(CookieService.REFRESH_COOKIE);
  }

  /** Correctly signed, but expired a minute ago. */
  private String expiredAccessToken() {
    Instant past = Instant.now().minusSeconds(3600);
    JwtClaimsSet claims =
        JwtClaimsSet.builder()
            .subject(UUID.randomUUID().toString())
            .claim(TokenService.ROLE_CLAIM, "TRADER")
            .issuedAt(past)
            .expiresAt(Instant.now().minusSeconds(60))
            .build();
    return jwtEncoder
        .encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
        .getTokenValue();
  }

  private static String registerJson(String email, String password, String displayName) {
    return """
        {"email": "%s", "password": "%s", "displayName": "%s"}
        """
        .formatted(email, password, displayName);
  }

  private static String loginJson(String email, String password) {
    return """
        {"email": "%s", "password": "%s"}
        """
        .formatted(email, password);
  }
}
