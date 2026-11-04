package com.group6.horizon.common;

import org.springframework.http.HttpStatus;

/** A failure the user should see. Rendered as a ProblemDetail by {@link GlobalExceptionHandler}. */
public class ApiException extends RuntimeException {

  private final HttpStatus status;
  private final ErrorCode code;

  public ApiException(HttpStatus status, ErrorCode code, String detail) {
    super(detail);
    this.status = status;
    this.code = code;
  }

  public HttpStatus getStatus() {
    return status;
  }

  public ErrorCode getCode() {
    return code;
  }
}
