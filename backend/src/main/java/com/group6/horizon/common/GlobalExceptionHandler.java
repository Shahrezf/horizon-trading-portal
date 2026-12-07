package com.group6.horizon.common;

import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Every error leaves as an RFC 7807 ProblemDetail with a {@code code} (docs/openapi.yaml). Spring's
 * own exceptions keep their status and gain a code; anything unexpected becomes a 500 that reveals
 * nothing.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

  private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

  @ExceptionHandler(ApiException.class)
  ResponseEntity<ProblemDetail> handleApiException(ApiException ex) {
    ResponseEntity.BodyBuilder response = ResponseEntity.status(ex.getStatus());
    if (ex.getRetryAfterSeconds() != null) {
      response.header(HttpHeaders.RETRY_AFTER, String.valueOf(ex.getRetryAfterSeconds()));
    }
    ProblemDetail problem = ProblemDetails.of(ex.getStatus(), ex.getCode(), ex.getMessage());
    if (ex.getFieldErrors() != null) {
      problem.setProperty(ProblemDetails.FIELD_ERRORS, ex.getFieldErrors());
    }
    return response.body(problem);
  }

  @ExceptionHandler(Exception.class)
  ResponseEntity<ProblemDetail> handleUnexpected(Exception ex) throws Exception {
    if (ex instanceof AccessDeniedException || ex instanceof AuthenticationException) {
      throw ex; // Spring Security's handlers answer these (401/403)
    }
    log.error("Unhandled exception", ex);
    return ResponseEntity.internalServerError()
        .body(
            ProblemDetails.of(
                HttpStatus.INTERNAL_SERVER_ERROR,
                ErrorCode.INTERNAL_ERROR,
                "Something went wrong. Please try again."));
  }

  /** One message per field so the UI can show it under the input (TC001, TC009). */
  @Override
  protected ResponseEntity<Object> handleMethodArgumentNotValid(
      MethodArgumentNotValidException ex,
      HttpHeaders headers,
      HttpStatusCode status,
      WebRequest request) {
    Map<String, FieldError> chosen = new LinkedHashMap<>();
    for (FieldError error : ex.getBindingResult().getFieldErrors()) {
      // A blank field also fails its other rules; "X is required." is the message to show
      chosen.merge(
          error.getField(),
          error,
          (kept, next) -> isNotBlank(next) && !isNotBlank(kept) ? next : kept);
    }
    Map<String, String> fieldErrors = new LinkedHashMap<>();
    chosen.forEach((field, error) -> fieldErrors.put(field, error.getDefaultMessage()));

    ProblemDetail problem =
        ProblemDetails.of(status, ErrorCode.VALIDATION_FAILED, "Some fields need attention.");
    problem.setProperty(ProblemDetails.FIELD_ERRORS, fieldErrors);
    return handleExceptionInternal(ex, problem, headers, status, request);
  }

  @Override
  protected ResponseEntity<Object> handleExceptionInternal(
      Exception ex,
      Object body,
      HttpHeaders headers,
      HttpStatusCode statusCode,
      WebRequest request) {
    ResponseEntity<Object> response =
        super.handleExceptionInternal(ex, body, headers, statusCode, request);
    if (response != null && response.getBody() instanceof ProblemDetail problem) {
      Map<String, Object> properties = problem.getProperties();
      if (properties == null || !properties.containsKey(ProblemDetails.CODE)) {
        problem.setProperty(ProblemDetails.CODE, codeFor(statusCode).name());
      }
    }
    return response;
  }

  private static boolean isNotBlank(FieldError error) {
    return "NotBlank".equals(error.getCode());
  }

  private static ErrorCode codeFor(HttpStatusCode status) {
    return switch (status.value()) {
      case 401 -> ErrorCode.UNAUTHENTICATED;
      case 403 -> ErrorCode.FORBIDDEN;
      case 404 -> ErrorCode.NOT_FOUND;
      default -> status.is4xxClientError() ? ErrorCode.VALIDATION_FAILED : ErrorCode.INTERNAL_ERROR;
    };
  }
}
