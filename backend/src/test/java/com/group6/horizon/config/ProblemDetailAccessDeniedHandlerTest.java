package com.group6.horizon.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.group6.horizon.audit.AuditEvent;
import com.group6.horizon.audit.AuditLogService;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.csrf.MissingCsrfTokenException;

/** Every 403 leaves an audit row (T16, NFR-09, TC004). */
class ProblemDetailAccessDeniedHandlerTest {

  private final AuditLogService audit = mock(AuditLogService.class);
  private final ProblemDetailAccessDeniedHandler handler =
      new ProblemDetailAccessDeniedHandler(new ObjectMapper(), audit);

  @AfterEach
  void clearContext() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void aForbiddenRequestIsAuditedWithTheSignedInUser() throws Exception {
    UUID userId = UUID.randomUUID();
    Jwt jwt =
        Jwt.withTokenValue("t")
            .header("alg", "HS256")
            .subject(userId.toString())
            .issuedAt(Instant.now())
            .build();
    SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    MockHttpServletRequest request = new MockHttpServletRequest("DELETE", "/api/v1/admin/reset");
    request.setRemoteAddr("203.0.113.7");
    MockHttpServletResponse response = new MockHttpServletResponse();

    handler.handle(request, response, new AccessDeniedException("no"));

    assertThat(response.getStatus()).isEqualTo(403);
    assertThat(response.getContentAsString()).contains("\"code\":\"FORBIDDEN\"");
    verify(audit)
        .record(
            eq(AuditEvent.FORBIDDEN),
            eq(userId),
            eq(Map.of("method", "DELETE", "path", "/api/v1/admin/reset")),
            eq("203.0.113.7"));
  }

  @Test
  void aForbiddenRequestWithoutASessionIsAuditedWithoutAUser() throws Exception {
    MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/secret");
    handler.handle(request, new MockHttpServletResponse(), new AccessDeniedException("no"));

    verify(audit)
        .record(
            eq(AuditEvent.FORBIDDEN),
            isNull(),
            eq(Map.of("method", "GET", "path", "/api/v1/secret")),
            eq(request.getRemoteAddr()));
  }

  @Test
  void aCsrfRejectionStaysItsOwnEvent() throws Exception {
    MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/trades");
    MockHttpServletResponse response = new MockHttpServletResponse();

    handler.handle(request, response, new MissingCsrfTokenException(null));

    assertThat(response.getContentAsString()).contains("\"code\":\"CSRF_INVALID\"");
    verify(audit)
        .record(
            eq(AuditEvent.CSRF_REJECTED),
            isNull(),
            eq(Map.of("method", "POST", "path", "/api/v1/trades")),
            eq(request.getRemoteAddr()));
  }
}
