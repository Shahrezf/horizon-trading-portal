package com.group6.horizon.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.group6.horizon.TestAuthKey;
import com.group6.horizon.TestcontainersConfiguration;
import com.group6.horizon.audit.AuditEvent;
import com.group6.horizon.audit.AuditLogRepository;
import com.group6.horizon.mail.RecordingEmailSender;
import jakarta.servlet.http.Cookie;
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

/** The settings page's account endpoints (F5, FR-01, NFR-03, NFR-09), against Postgres. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, RecordingEmailSender.Config.class})
class AccountSettingsIntegrationTest {

  private static final String PASSWORD = "correct-horse-battery";
  private static final String NEW_PASSWORD = "a-brand-new-password";

  @Autowired private MockMvc mvc;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private AuditLogRepository auditLog;

  @DynamicPropertySource
  static void properties(DynamicPropertyRegistry registry) {
    TestAuthKey.register(registry);
  }

  @BeforeEach
  void cleanDatabase() {
    jdbc.execute(
        "TRUNCATE audit_log, email_verification_tokens, refresh_sessions, users"
            + " RESTART IDENTITY CASCADE");
  }

  // ---------------------------------------------------------------- profile

  @Test
  void renameTrimsAndReturnsTheUser() throws Exception {
    MvcResult ada = register();
    mvc.perform(
            patch("/api/v1/auth/me")
                .with(csrf())
                .cookie(access(ada))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"displayName\": \"  Ada Lovelace \"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.displayName").value("Ada Lovelace"))
        .andExpect(jsonPath("$.email").value("ada@example.com"));
    mvc.perform(get("/api/v1/auth/me").cookie(access(ada)))
        .andExpect(jsonPath("$.displayName").value("Ada Lovelace"));
    assertThat(auditLog.findByEventType(AuditEvent.PROFILE_UPDATED)).hasSize(1);
  }

  @Test
  void renameValidatesLikeRegister() throws Exception {
    MvcResult ada = register();
    mvc.perform(
            patch("/api/v1/auth/me")
                .with(csrf())
                .cookie(access(ada))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"displayName\": \"   \"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.fieldErrors.displayName").value("Display name is required."));
  }

  @Test
  void theDisplayCurrencyIsSavedToTheAccount() throws Exception {
    // G9: USD by default; CAD is kept on the account and the name is left alone
    MvcResult ada = register();
    mvc.perform(get("/api/v1/auth/me").cookie(access(ada)))
        .andExpect(jsonPath("$.displayCurrency").value("USD"));
    mvc.perform(
            patch("/api/v1/auth/me")
                .with(csrf())
                .cookie(access(ada))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"displayCurrency\": \"CAD\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.displayCurrency").value("CAD"))
        .andExpect(jsonPath("$.displayName").value("Ada"));
    mvc.perform(get("/api/v1/auth/me").cookie(access(ada)))
        .andExpect(jsonPath("$.displayCurrency").value("CAD"));
  }

  @Test
  void aProfileUpdateNeedsSomethingToChange() throws Exception {
    MvcResult ada = register();
    for (String body : new String[] {"{}", "{\"displayCurrency\": \"EUR\"}"}) {
      mvc.perform(
              patch("/api/v1/auth/me")
                  .with(csrf())
                  .cookie(access(ada))
                  .contentType(MediaType.APPLICATION_JSON)
                  .content(body))
          .andExpect(status().isBadRequest());
    }
  }

  @Test
  void renameNeedsASessionAndCsrf() throws Exception {
    MvcResult ada = register();
    mvc.perform(
            patch("/api/v1/auth/me")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"displayName\": \"Eve\"}"))
        .andExpect(status().isUnauthorized());
    mvc.perform(
            patch("/api/v1/auth/me")
                .cookie(access(ada))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"displayName\": \"Eve\"}"))
        .andExpect(status().isForbidden());
  }

  // ---------------------------------------------------------------- guided tour (G10)

  @Test
  void theTourIsMarkedSeenOnceAndForAllDevices() throws Exception {
    MvcResult ada = register();
    mvc.perform(get("/api/v1/auth/me").cookie(access(ada)))
        .andExpect(jsonPath("$.tourSeen").value(false));

    mvc.perform(post("/api/v1/auth/me/tour").with(csrf()).cookie(access(ada)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.tourSeen").value(true));
    java.time.Instant first =
        jdbc.queryForObject("SELECT tour_seen_at FROM users", java.time.Instant.class);
    assertThat(first).isNotNull();

    // Seeing it again (restarted from Settings) keeps the first time
    mvc.perform(post("/api/v1/auth/me/tour").with(csrf()).cookie(access(ada)))
        .andExpect(status().isOk());
    assertThat(jdbc.queryForObject("SELECT tour_seen_at FROM users", java.time.Instant.class))
        .isEqualTo(first);

    // Another device signs in and sees it as done
    MvcResult phone = login(PASSWORD).andExpect(status().isOk()).andReturn();
    mvc.perform(get("/api/v1/auth/me").cookie(access(phone)))
        .andExpect(jsonPath("$.tourSeen").value(true));
  }

  @Test
  void markingTheTourNeedsASessionAndCsrf() throws Exception {
    MvcResult ada = register();
    mvc.perform(post("/api/v1/auth/me/tour").with(csrf())).andExpect(status().isUnauthorized());
    mvc.perform(post("/api/v1/auth/me/tour").cookie(access(ada))).andExpect(status().isForbidden());
    mvc.perform(get("/api/v1/auth/me").cookie(access(ada)))
        .andExpect(jsonPath("$.tourSeen").value(false));
  }

  // ---------------------------------------------------------------- password

  @Test
  void changingThePasswordSignsOutOtherDevicesButKeepsThisOne() throws Exception {
    MvcResult laptop = register();
    MvcResult phone = login(PASSWORD).andExpect(status().isOk()).andReturn();

    MvcResult changed =
        changePassword(laptop, PASSWORD, NEW_PASSWORD)
            .andExpect(status().isNoContent())
            .andReturn();

    // This browser got a fresh session that refreshes fine
    Cookie newRefresh = changed.getResponse().getCookie(CookieService.REFRESH_COOKIE);
    assertThat(newRefresh).isNotNull();
    refresh(newRefresh).andExpect(status().isNoContent());
    // The phone's session is gone, and so is this browser's old one
    refresh(refreshOf(phone)).andExpect(status().isUnauthorized());
    login(PASSWORD).andExpect(status().isUnauthorized());
    login(NEW_PASSWORD).andExpect(status().isOk());
    assertThat(auditLog.findByEventType(AuditEvent.PASSWORD_CHANGED)).hasSize(1);
  }

  @Test
  void aWrongCurrentPasswordIsAFieldErrorAndAudited() throws Exception {
    MvcResult ada = register();
    changePassword(ada, "not-my-password", NEW_PASSWORD)
        .andExpect(status().isBadRequest())
        .andExpect(
            jsonPath("$.fieldErrors.currentPassword").value("Your current password is incorrect."));
    assertThat(auditLog.findByEventType(AuditEvent.PASSWORD_CHANGE_FAILED)).hasSize(1);
    login(PASSWORD).andExpect(status().isOk());
  }

  @Test
  void fiveWrongCurrentPasswordsLockTheForm() throws Exception {
    MvcResult ada = register();
    for (int i = 0; i < 5; i++) {
      changePassword(ada, "guess-" + i, NEW_PASSWORD).andExpect(status().isBadRequest());
    }
    changePassword(ada, PASSWORD, NEW_PASSWORD)
        .andExpect(status().isTooManyRequests())
        .andExpect(jsonPath("$.code").value("RATE_LIMITED"));
  }

  @Test
  void theNewPasswordMustDifferAndFollowTheRules() throws Exception {
    MvcResult ada = register();
    changePassword(ada, PASSWORD, PASSWORD)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.fieldErrors.newPassword").exists());
    changePassword(ada, PASSWORD, "short")
        .andExpect(status().isBadRequest())
        .andExpect(
            jsonPath("$.fieldErrors.newPassword").value("Password must be 8 to 128 characters."));
  }

  // ---------------------------------------------------------------- sessions

  @Test
  void signOutEverywhereRevokesEveryDeviceAndClearsCookies() throws Exception {
    MvcResult laptop = register();
    MvcResult phone = login(PASSWORD).andExpect(status().isOk()).andReturn();

    MvcResult out =
        mvc.perform(post("/api/v1/auth/logout-all").with(csrf()).cookie(access(laptop)))
            .andExpect(status().isNoContent())
            .andReturn();

    assertThat(out.getResponse().getCookie(CookieService.ACCESS_COOKIE).getMaxAge()).isZero();
    assertThat(out.getResponse().getCookie(CookieService.REFRESH_COOKIE).getMaxAge()).isZero();
    refresh(refreshOf(laptop)).andExpect(status().isUnauthorized());
    refresh(refreshOf(phone)).andExpect(status().isUnauthorized());
    assertThat(auditLog.findByEventType(AuditEvent.LOGOUT_ALL)).hasSize(1);
  }

  @Test
  void signOutEverywhereNeedsASession() throws Exception {
    mvc.perform(post("/api/v1/auth/logout-all").with(csrf())).andExpect(status().isUnauthorized());
  }

  // ---------------------------------------------------------------- helpers

  private MvcResult register() throws Exception {
    return mvc.perform(
            post("/api/v1/auth/register")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"email": "ada@example.com", "password": "%s", "displayName": "Ada"}
                    """
                        .formatted(PASSWORD)))
        .andExpect(status().isCreated())
        .andReturn();
  }

  private ResultActions login(String password) throws Exception {
    return mvc.perform(
        post("/api/v1/auth/login")
            .with(csrf())
            .contentType(MediaType.APPLICATION_JSON)
            .content(
                """
                {"email": "ada@example.com", "password": "%s"}
                """
                    .formatted(password)));
  }

  private ResultActions changePassword(MvcResult session, String current, String next)
      throws Exception {
    return mvc.perform(
        post("/api/v1/auth/password")
            .with(csrf())
            .cookie(access(session))
            .contentType(MediaType.APPLICATION_JSON)
            .content(
                """
                {"currentPassword": "%s", "newPassword": "%s"}
                """
                    .formatted(current, next)));
  }

  private ResultActions refresh(Cookie refreshCookie) throws Exception {
    return mvc.perform(post("/api/v1/auth/refresh").with(csrf()).cookie(refreshCookie));
  }

  private static Cookie access(MvcResult result) {
    return result.getResponse().getCookie(CookieService.ACCESS_COOKIE);
  }

  private static Cookie refreshOf(MvcResult result) {
    return result.getResponse().getCookie(CookieService.REFRESH_COOKIE);
  }
}
