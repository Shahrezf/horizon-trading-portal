package com.group6.horizon.common;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URI;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;

/** Builds RFC 7807 ProblemDetails carrying Horizon's {@code code} extension member. */
public final class ProblemDetails {

  public static final String CODE = "code";
  public static final String FIELD_ERRORS = "fieldErrors";

  private ProblemDetails() {}

  public static ProblemDetail of(HttpStatusCode status, ErrorCode code, String detail) {
    ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
    problem.setProperty(CODE, code.name());
    return problem;
  }

  /**
   * Writes a ProblemDetail straight to the response. For security filters and handlers, which run
   * before Spring MVC and its message converters.
   */
  public static void write(
      HttpServletRequest request,
      HttpServletResponse response,
      ObjectMapper objectMapper,
      HttpStatusCode status,
      ErrorCode code,
      String detail)
      throws IOException {
    ProblemDetail problem = of(status, code, detail);
    problem.setInstance(URI.create(request.getRequestURI()));
    response.setStatus(status.value());
    response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    objectMapper.writeValue(response.getOutputStream(), problem);
  }
}
