package com.group6.horizon;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.group6.horizon.audit.AuditLogService;
import com.group6.horizon.auth.CsrfController;
import com.group6.horizon.common.HealthController;
import com.group6.horizon.config.JwtConfig;
import com.group6.horizon.config.SecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Guards the deny-by-default and CSRF baseline that every later feature builds on. */
@WebMvcTest(controllers = {HealthController.class, CsrfController.class})
@Import({SecurityConfig.class, JwtConfig.class})
class SecurityBaselineTest {

  @Autowired private MockMvc mvc;

  @MockitoBean private AuditLogService audit;

  @DynamicPropertySource
  static void authKey(DynamicPropertyRegistry registry) {
    TestAuthKey.register(registry);
  }

  @Test
  void healthIsPublic() throws Exception {
    mvc.perform(get("/api/v1/health"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("UP"));
  }

  @Test
  void protectedRouteWithoutSessionReturns401() throws Exception {
    // TC003 baseline: anything not explicitly public needs a session
    mvc.perform(get("/api/v1/portfolio")).andExpect(status().isUnauthorized());
  }

  @Test
  void stateChangeWithoutCsrfIsRejected() throws Exception {
    // TC004 baseline: POST without a CSRF token is refused
    mvc.perform(post("/api/v1/auth/login")).andExpect(status().isForbidden());
  }

  @Test
  void stateChangeWithCsrfPassesTheCsrfFilter() throws Exception {
    int code =
        mvc.perform(post("/api/v1/auth/login").with(csrf())).andReturn().getResponse().getStatus();
    assertThat(code).isNotEqualTo(403);
  }

  @Test
  void csrfEndpointIssuesJavascriptReadableCookie() throws Exception {
    mvc.perform(get("/api/v1/auth/csrf"))
        .andExpect(status().isOk())
        .andExpect(cookie().exists("XSRF-TOKEN"))
        .andExpect(cookie().httpOnly("XSRF-TOKEN", false))
        .andExpect(jsonPath("$.headerName").value("X-XSRF-TOKEN"));
  }
}
