package com.group6.horizon.common;

import org.springframework.http.HttpStatus;

/** A failure the user should see. Rendered as a ProblemDetail by {@link GlobalExceptionHandler}. */
public class ApiException extends RuntimeException {

  private final HttpStatus status;
  private final ErrorCode code;

  /** Seconds for the Retry-After header, or null. Set for 429 RATE_LIMITED. */
  private final Long retryAfterSeconds;

  public ApiException(HttpStatus status, ErrorCode code, String detail) {
    this(status, code, detail, null);
  }

  public ApiException(HttpStatus status, ErrorCode code, String detail, Long retryAfterSeconds) {
    super(detail);
    this.status = status;
    this.code = code;
    this.retryAfterSeconds = retryAfterSeconds;
  }

  public Long getRetryAfterSeconds() {
    return retryAfterSeconds;
  }

  public HttpStatus getStatus() {
    return status;
  }

  public ErrorCode getCode() {
    return code;
  }
}
