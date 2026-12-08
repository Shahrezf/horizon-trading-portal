package com.group6.horizon.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.group6.horizon.TestAuthKey;
import com.group6.horizon.TestcontainersConfiguration;
import com.group6.horizon.audit.AuditEvent;
import com.group6.horizon.audit.AuditLog;
import com.group6.horizon.audit.AuditLogRepository;
import com.group6.horizon.mail.OutgoingEmail;
import com.group6.horizon.mail.RecordingEmailSender;
import jakarta.servlet.http.Cookie;
import java.util.List;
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

/** Forgot password (F4, FR-01, NFR-03, NFR-09), against Postgres with a recording mail sender. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, RecordingEmailSender.Config.class})
class PasswordResetIntegrationTest {

  private static final String OLD_PASSWORD = "correct-horse-battery";
  private static final String NEW_PASSWORD = "a-brand-new-password";
  private static final Pattern TOKEN = Pattern.compile("reset-password\\?token=([A-Za-z0-9_-]+)");

  @Autowired private MockMvc mvc;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private AuditLogRepository auditLog;
  @Autowired private RecordingEmailSender mail;

  @DynamicPropertySource
  static void properties(DynamicPropertyRegistry registry) {
    TestAuthKey.register(registry);
    registry.add("app.auth.password-reset.link-base-url", () -> "https://horizon.test/");
  }

  @BeforeEach
  void reset() {
    jdbc.execute(
        "TRUNCATE audit_log, password_reset_tokens, email_verification_tokens, refresh_sessions,"
            + " users RESTART IDENTITY CASCADE");
    mail.clear();
  }

  @Test
  void knownEmailGetsASingleUseLinkAndOnlyTheHashIsStored() throws Exception {
    register("ada@example.com");
    mail.clear();

    forgot("Ada@Example.com", "10.0.0.1").andExpect(status().isAccepted());

    assertThat(mail.sent()).hasSize(1);
    OutgoingEmail email = mail.last();
    assertThat(email.to()).isEqualTo("ada@example.com");
    assertThat(email.subject()).isEqualTo("Reset your Horizon password");
    assertThat(email.text()).contains("https://horizon.test/reset-password?token=");
    assertThat(email.html()).contains("https://horizon.test/reset-password?token=");
    assertThat(email.text()).contains("expires in 1 hour").contains("No real money is involved");
    String token = tokenFrom(email);
    assertThat(jdbc.queryForObject("SELECT token_hash FROM password_reset_tokens", String.class))
        .isEqualTo(TokenService.hash(token))
        .isNotEqualTo(token);
  }

  @Test
  void unknownEmailLooksTheSameButSendsNothing() throws Exception {
    forgot("nobody@example.com", "10.0.0.1").andExpect(status().isAccepted());

    assertThat(mail.sent()).isEmpty();
    List<AuditLog> requested = auditLog.findByEventType(AuditEvent.PASSWORD_RESET_REQUESTED);
    assertThat(requested).hasSize(1);
    assertThat(requested.getFirst().getDetail())
        .containsEntry("email", "nobody@example.com")
        .containsEntry("accountExists", false);
  }

  @Test
  void resetSetsTheNewPasswordAndSignsOutEveryDevice() throws Exception {
    MvcResult registered = register("ada@example.com");
    Cookie oldRefresh = registered.getResponse().getCookie(CookieService.REFRESH_COOKIE);
    forgot("ada@example.com", "10.0.0.1");

    resetWith(tokenFrom(mail.last()), NEW_PASSWORD).andExpect(status().isNoContent());

    login("ada@example.com", OLD_PASSWORD).andExpect(status().isUnauthorized());
    login("ada@example.com", NEW_PASSWORD)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.emailVerified").value(true));
    mvc.perform(post("/api/v1/auth/refresh").with(csrf()).cookie(oldRefresh))
        .andExpect(status().isUnauthorized());
    assertThat(auditLog.findByEventType(AuditEvent.PASSWORD_RESET)).hasSize(1);
  }

  @Test
  void aLinkWorksOnce() throws Exception {
    register("ada@example.com");
    forgot("ada@example.com", "10.0.0.1");
    String token = tokenFrom(mail.last());

    resetWith(token, NEW_PASSWORD).andExpect(status().isNoContent());
    resetWith(token, "yet-another-password")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("RESET_TOKEN_INVALID"));
    login("ada@example.com", NEW_PASSWORD).andExpect(status().isOk());
    assertThat(auditLog.findByEventType(AuditEvent.PASSWORD_RESET_FAILED)).hasSize(1);
  }

  @Test
  void aNewerEmailReplacesTheOlderLink() throws Exception {
    register("ada@example.com");
    forgot("ada@example.com", "10.0.0.1");
    String first = tokenFrom(mail.last());
    jdbc.update("UPDATE audit_log SET created_at = now() - interval '2 minutes'");
    forgot("ada@example.com", "10.0.0.1").andExpect(status().isAccepted());

    resetWith(first, NEW_PASSWORD)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("RESET_TOKEN_INVALID"));
    resetWith(tokenFrom(mail.last()), NEW_PASSWORD).andExpect(status().isNoContent());
  }

  @Test
  void anExpiredLinkIsRefused() throws Exception {
    register("ada@example.com");
    forgot("ada@example.com", "10.0.0.1");
    jdbc.update(
        "UPDATE password_reset_tokens SET created_at = now() - interval '2 hours',"
            + " expires_at = now() - interval '1 hour'");

    resetWith(tokenFrom(mail.last()), NEW_PASSWORD)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("RESET_TOKEN_EXPIRED"));
    login("ada@example.com", OLD_PASSWORD).andExpect(status().isOk());
  }

  @Test
  void unknownTokenAndShortPasswordAreRefused() throws Exception {
    resetWith("never-issued", NEW_PASSWORD)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("RESET_TOKEN_INVALID"));
    resetWith("never-issued", "short")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
        .andExpect(jsonPath("$.fieldErrors.newPassword").exists());
  }

  @Test
  void oneRequestAMinutePerEmailKnownOrNot() throws Exception {
    register("ada@example.com");
    forgot("ada@example.com", "10.0.0.1").andExpect(status().isAccepted());
    forgot("ada@example.com", "10.0.0.2")
        .andExpect(status().isTooManyRequests())
        .andExpect(jsonPath("$.code").value("RATE_LIMITED"))
        .andExpect(header().exists("Retry-After"));

    forgot("nobody@example.com", "10.0.0.3").andExpect(status().isAccepted());
    forgot("nobody@example.com", "10.0.0.4").andExpect(status().isTooManyRequests());
  }

  @Test
  void fiveRequestsAnHourPerIp() throws Exception {
    for (int i = 0; i < 5; i++) {
      forgot("user" + i + "@example.com", "10.0.0.9").andExpect(status().isAccepted());
    }
    forgot("user5@example.com", "10.0.0.9").andExpect(status().isTooManyRequests());
    forgot("user5@example.com", "10.0.0.10").andExpect(status().isAccepted());
  }

  @Test
  void bothEndpointsNeedCsrf() throws Exception {
    mvc.perform(
            post("/api/v1/auth/password/forgot")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\": \"ada@example.com\"}"))
        .andExpect(status().isForbidden());
    mvc.perform(
            post("/api/v1/auth/password/reset")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\": \"x\", \"newPassword\": \"" + NEW_PASSWORD + "\"}"))
        .andExpect(status().isForbidden());
  }

  // ---------------------------------------------------------------- helpers

  private MvcResult register(String email) throws Exception {
    return mvc.perform(
            post("/api/v1/auth/register")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"email": "%s", "password": "%s", "displayName": "Ada"}
                    """
                        .formatted(email, OLD_PASSWORD)))
        .andExpect(status().isCreated())
        .andReturn();
  }

  private ResultActions login(String email, String password) throws Exception {
    return mvc.perform(
        post("/api/v1/auth/login")
            .with(csrf())
            .contentType(MediaType.APPLICATION_JSON)
            .content(
                """
                {"email": "%s", "password": "%s"}
                """
                    .formatted(email, password)));
  }

  private ResultActions forgot(String email, String ip) throws Exception {
    return mvc.perform(
        post("/api/v1/auth/password/forgot")
            .with(csrf())
            .with(
                request -> {
                  request.setRemoteAddr(ip);
                  return request;
                })
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"email\": \"" + email + "\"}"));
  }

  private ResultActions resetWith(String token, String newPassword) throws Exception {
    return mvc.perform(
        post("/api/v1/auth/password/reset")
            .with(csrf())
            .contentType(MediaType.APPLICATION_JSON)
            .content(
                """
                {"token": "%s", "newPassword": "%s"}
                """
                    .formatted(token, newPassword)));
  }

  private static String tokenFrom(OutgoingEmail email) {
    Matcher m = TOKEN.matcher(email.text());
    assertThat(m.find()).as("reset link in the email").isTrue();
    return m.group(1);
  }
}
