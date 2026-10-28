package com.group6.horizon.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.group6.horizon.audit.AuditEvent;
import com.group6.horizon.audit.AuditLogService;
import com.group6.horizon.common.ClientInfo;
import com.group6.horizon.common.ErrorCode;
import com.group6.horizon.common.ProblemDetails;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.csrf.CsrfException;

/**
 * 403s. A missing or wrong CSRF token is a security event: audited and answered with CSRF_INVALID
 * (NFR-02, NFR-09, TC004). Anything else is FORBIDDEN.
 */
public class ProblemDetailAccessDeniedHandler implements AccessDeniedHandler {

  private final ObjectMapper objectMapper;
  private final AuditLogService audit;

  public ProblemDetailAccessDeniedHandler(ObjectMapper objectMapper, AuditLogService audit) {
    this.objectMapper = objectMapper;
    this.audit = audit;
  }

  @Override
  public void handle(
      HttpServletRequest request,
      HttpServletResponse response,
      AccessDeniedException accessDeniedException)
      throws IOException {
    if (accessDeniedException instanceof CsrfException) {
      // The CSRF filter runs before authentication, so no user is known here
      audit.record(
          AuditEvent.CSRF_REJECTED,
          null,
          Map.of("method", request.getMethod(), "path", request.getRequestURI()),
          ClientInfo.from(request).ip());
      ProblemDetails.write(
          request,
          response,
          objectMapper,
          HttpStatus.FORBIDDEN,
          ErrorCode.CSRF_INVALID,
          "Your security token is missing or expired. Refresh the page and try again.");
      return;
    }
    ProblemDetails.write(
        request,
        response,
        objectMapper,
        HttpStatus.FORBIDDEN,
        ErrorCode.FORBIDDEN,
        "You don't have access to this.");
  }
}
