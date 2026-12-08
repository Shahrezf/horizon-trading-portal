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
import com.group6.horizon.audit.AuditLogRepository;
import com.group6.horizon.mail.RecordingEmailSender;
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
import org.springframework.test.web.servlet.ResultActions;

/** Failed-login limits per email and per IP (F3, NFR-09), against Postgres. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, RecordingEmailSender.Config.class})
class LoginRateLimitIntegrationTest {

  private static final String PASSWORD = "correct-horse-battery";

  @Autowired private MockMvc mvc;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private AuditLogRepository auditLog;

  @DynamicPropertySource
  static void properties(DynamicPropertyRegistry registry) {
    TestAuthKey.register(registry);
    registry.add("app.auth.login-limit.max-per-email", () -> "5");
    registry.add("app.auth.login-limit.max-per-ip", () -> "8");
    registry.add("app.auth.login-limit.window", () -> "15m");
  }

  @BeforeEach
  void cleanDatabase() {
    jdbc.execute(
        "TRUNCATE audit_log, email_verification_tokens, refresh_sessions, users"
            + " RESTART IDENTITY CASCADE");
  }

  @Test
  void fiveFailuresLockTheEmailEvenForTheRightPassword() throws Exception {
    register("ada@example.com");
    for (int i = 0; i < 5; i++) {
      login("ada@example.com", "wrong-password", "10.0.0.1").andExpect(status().isUnauthorized());
    }

    login("Ada@Example.com", PASSWORD, "10.0.0.1")
        .andExpect(status().isTooManyRequests())
        .andExpect(jsonPath("$.code").value("RATE_LIMITED"))
        .andExpect(
            jsonPath("$.detail")
                .value("Too many failed sign-in attempts. Try again in 15 minutes."))
        .andExpect(header().exists("Retry-After"));

    long retryAfter =
        Long.parseLong(
            login("ada@example.com", PASSWORD, "10.0.0.2")
                .andExpect(status().isTooManyRequests())
                .andReturn()
                .getResponse()
                .getHeader("Retry-After"));
    assertThat(retryAfter).isBetween(800L, 900L);
    assertThat(auditLog.findByEventType(AuditEvent.LOGIN_RATE_LIMITED)).hasSize(2);
    // Refused attempts are not failures, so they do not extend the lockout
    assertThat(auditLog.findByEventType(AuditEvent.LOGIN_FAILED)).hasSize(5);
  }

  @Test
  void fourFailuresStillAllowTheRightPassword() throws Exception {
    register("ada@example.com");
    for (int i = 0; i < 4; i++) {
      login("ada@example.com", "wrong-password", "10.0.0.1").andExpect(status().isUnauthorized());
    }
    login("ada@example.com", PASSWORD, "10.0.0.1").andExpect(status().isOk());
  }

  @Test
  void unknownEmailsAreLimitedTheSameWay() throws Exception {
    for (int i = 0; i < 5; i++) {
      login("nobody@example.com", "guess", "10.0.0.1").andExpect(status().isUnauthorized());
    }
    login("nobody@example.com", "guess", "10.0.0.1").andExpect(status().isTooManyRequests());
  }

  @Test
  void oneIpTryingManyEmailsIsLimited() throws Exception {
    register("ada@example.com");
    for (int i = 0; i < 8; i++) {
      login("user" + i + "@example.com", "guess", "10.0.0.9").andExpect(status().isUnauthorized());
    }
    login("ada@example.com", PASSWORD, "10.0.0.9").andExpect(status().isTooManyRequests());
    // Another network is not affected
    login("ada@example.com", PASSWORD, "10.0.0.10").andExpect(status().isOk());
  }

  @Test
  void theLockLiftsOnceTheFailuresAreOlderThanTheWindow() throws Exception {
    register("ada@example.com");
    for (int i = 0; i < 5; i++) {
      login("ada@example.com", "wrong-password", "10.0.0.1").andExpect(status().isUnauthorized());
    }
    login("ada@example.com", PASSWORD, "10.0.0.1").andExpect(status().isTooManyRequests());

    jdbc.update(
        "UPDATE audit_log SET created_at = now() - interval '16 minutes'"
            + " WHERE event_type = 'LOGIN_FAILED'");
    login("ada@example.com", PASSWORD, "10.0.0.1").andExpect(status().isOk());
  }

  // ---------------------------------------------------------------- helpers

  private void register(String email) throws Exception {
    mvc.perform(
            post("/api/v1/auth/register")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"email": "%s", "password": "%s", "displayName": "Ada"}
                    """
                        .formatted(email, PASSWORD)))
        .andExpect(status().isCreated());
  }

  private ResultActions login(String email, String password, String ip) throws Exception {
    return mvc.perform(
        post("/api/v1/auth/login")
            .with(csrf())
            .with(
                request -> {
                  request.setRemoteAddr(ip);
                  return request;
                })
            .contentType(MediaType.APPLICATION_JSON)
            .content(
                """
                {"email": "%s", "password": "%s"}
                """
                    .formatted(email, password)));
  }
}
