package com.group6.horizon.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.group6.horizon.TestAuthKey;
import com.group6.horizon.TestcontainersConfiguration;
import com.group6.horizon.audit.AuditEvent;
import com.group6.horizon.audit.AuditLogRepository;
import com.group6.horizon.mail.OutgoingEmail;
import com.group6.horizon.mail.RecordingEmailSender;
import jakarta.servlet.http.Cookie;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

/** Email verification at sign-up (FR-01), against Postgres with a recording mail sender. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, RecordingEmailSender.Config.class})
class EmailVerificationIntegrationTest {

  private static final Pattern TOKEN = Pattern.compile("verify-email\\?token=([A-Za-z0-9_-]+)");

  @Autowired private MockMvc mvc;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private AuditLogRepository auditLog;
  @Autowired private RecordingEmailSender mail;

  @DynamicPropertySource
  static void properties(DynamicPropertyRegistry registry) {
    TestAuthKey.register(registry);
    registry.add("app.auth.email-verification.link-base-url", () -> "https://horizon.test/");
  }

  @BeforeEach
  void reset() {
    jdbc.execute(
        "TRUNCATE audit_log, email_verification_tokens, refresh_sessions, users"
            + " RESTART IDENTITY CASCADE");
    mail.clear();
  }

  @Test
  void registerEmailsALinkAndStoresOnlyTheHash() throws Exception {
    MvcResult registered = register("Ada@Example.com", "Ada");
    assertThat(registered.getResponse().getContentAsString()).contains("\"emailVerified\":false");

    assertThat(mail.sent()).hasSize(1);
    OutgoingEmail email = mail.last();
    assertThat(email.to()).isEqualTo("ada@example.com");
    assertThat(email.subject()).isEqualTo("Confirm your email for Horizon");
    assertThat(email.html()).contains("https://horizon.test/verify-email?token=");
    assertThat(email.text()).contains("https://horizon.test/verify-email?token=");
    assertThat(email.text()).contains("No real money is involved"); // NFR-08
    assertThat(email.html()).contains("No real money is involved");

    String token = tokenFrom(email);
    String stored =
        jdbc.queryForObject("SELECT token_hash FROM email_verification_tokens", String.class);
    assertThat(stored).isEqualTo(TokenService.hash(token)).isNotEqualTo(token);
    assertThat(auditLog.findByEventType(AuditEvent.EMAIL_VERIFICATION_SENT)).hasSize(1);
  }

  @Test
  void displayNameIsEscapedInTheHtml() throws Exception {
    register("ada@example.com", "<b>Ada</b>");
    assertThat(mail.last().html()).contains("&lt;b&gt;Ada&lt;/b&gt;").doesNotContain("<b>Ada");
  }

  @Test
  void theLinkVerifiesTheAccountAndCanBeOpenedAgain() throws Exception {
    MvcResult registered = register("ada@example.com", "Ada");
    String token = tokenFrom(mail.last());

    verify(token).andExpect(status().isNoContent());
    mvc.perform(get("/api/v1/auth/me").cookie(accessCookie(registered)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.emailVerified").value(true));
    assertThat(auditLog.findByEventType(AuditEvent.EMAIL_VERIFIED)).hasSize(1);

    // A second click (or a mail scanner first) must not show the user an error
    verify(token).andExpect(status().isNoContent());
    assertThat(auditLog.findByEventType(AuditEvent.EMAIL_VERIFIED)).hasSize(1);
  }

  @Test
  void verifyNeedsNoSessionAndIgnoresAStaleAccessCookie() throws Exception {
    register("ada@example.com", "Ada");
    mvc.perform(
            post("/api/v1/auth/verify-email")
                .with(csrf())
                .cookie(new Cookie("hz_access", "not-a-jwt"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(tokenJson(tokenFrom(mail.last()))))
        .andExpect(status().isNoContent());
  }

  @Test
  void unknownTokenIsRejectedAndAudited() throws Exception {
    verify("this-token-was-never-issued")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VERIFICATION_TOKEN_INVALID"));
    assertThat(auditLog.findByEventType(AuditEvent.EMAIL_VERIFICATION_FAILED)).hasSize(1);
  }

  @Test
  void blankTokenIsAValidationError() throws Exception {
    verify("")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
  }

  @Test
  void expiredTokenIsRejected() throws Exception {
    register("ada@example.com", "Ada");
    jdbc.update(
        "UPDATE email_verification_tokens SET created_at = now() - interval '2 days',"
            + " expires_at = now() - interval '1 day'");

    verify(tokenFrom(mail.last()))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VERIFICATION_TOKEN_EXPIRED"));
  }

  @Test
  void resendIsRateLimitedThenReplacesTheOldLink() throws Exception {
    MvcResult registered = register("ada@example.com", "Ada");
    String firstToken = tokenFrom(mail.last());

    resend(registered)
        .andExpect(status().isTooManyRequests())
        .andExpect(jsonPath("$.code").value("RATE_LIMITED"))
        .andExpect(header().exists("Retry-After"));
    assertThat(mail.sent()).hasSize(1);

    backdateTokens("2 minutes");
    resend(registered).andExpect(status().isNoContent());
    assertThat(mail.sent()).hasSize(2);
    String secondToken = tokenFrom(mail.last());

    verify(firstToken)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VERIFICATION_TOKEN_INVALID"));
    verify(secondToken).andExpect(status().isNoContent());
  }

  @Test
  void resendStopsAfterTheDailyCap() throws Exception {
    MvcResult registered = register("ada@example.com", "Ada");
    for (int i = 0; i < 4; i++) {
      backdateTokens("2 minutes");
      resend(registered).andExpect(status().isNoContent());
    }
    backdateTokens("2 minutes");
    resend(registered)
        .andExpect(status().isTooManyRequests())
        .andExpect(jsonPath("$.code").value("RATE_LIMITED"));
    assertThat(mail.sent()).hasSize(5);
  }

  @Test
  void resendNeedsASessionAndAnUnverifiedAccount() throws Exception {
    mvc.perform(post("/api/v1/auth/verify-email/resend").with(csrf()))
        .andExpect(status().isUnauthorized());

    MvcResult registered = register("ada@example.com", "Ada");
    verify(tokenFrom(mail.last())).andExpect(status().isNoContent());
    backdateTokens("2 minutes");
    resend(registered)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("EMAIL_ALREADY_VERIFIED"));
  }

  @Test
  void aMailOutageDoesNotBreakRegistration() throws Exception {
    mail.failNextSends(true);
    MvcResult registered = register("ada@example.com", "Ada");
    assertThat(mail.sent()).isEmpty();
    assertThat(auditLog.findByEventType(AuditEvent.EMAIL_VERIFICATION_SENT)).isEmpty();

    // The user can ask again once mail works
    mail.failNextSends(false);
    backdateTokens("2 minutes");
    resend(registered).andExpect(status().isNoContent());
    assertThat(mail.sent()).hasSize(1);
  }

  // ---------------------------------------------------------------- helpers

  private MvcResult register(String email, String displayName) throws Exception {
    return mvc.perform(
            post("/api/v1/auth/register")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"email": "%s", "password": "correct-horse-battery", "displayName": "%s"}
                    """
                        .formatted(email, displayName)))
        .andExpect(status().isCreated())
        .andReturn();
  }

  private ResultActions verify(String token) throws Exception {
    return mvc.perform(
        post("/api/v1/auth/verify-email")
            .with(csrf())
            .contentType(MediaType.APPLICATION_JSON)
            .content(tokenJson(token)));
  }

  private ResultActions resend(MvcResult session) throws Exception {
    return mvc.perform(
        post("/api/v1/auth/verify-email/resend").with(csrf()).cookie(accessCookie(session)));
  }

  /** Moves every token into the past, as if the resend cooldown had passed. */
  private void backdateTokens(String interval) {
    jdbc.update(
        "UPDATE email_verification_tokens SET created_at = created_at - interval '"
            + interval
            + "'");
  }

  private static String tokenFrom(OutgoingEmail email) {
    Matcher matcher = TOKEN.matcher(email.text());
    assertThat(matcher.find()).as("link in email").isTrue();
    return matcher.group(1);
  }

  private static String tokenJson(String token) {
    return "{\"token\": \"" + token + "\"}";
  }

  private static Cookie accessCookie(MvcResult result) {
    return result.getResponse().getCookie(CookieService.ACCESS_COOKIE);
  }
}
