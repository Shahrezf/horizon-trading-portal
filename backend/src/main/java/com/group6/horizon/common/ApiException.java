package com.group6.horizon.common;

import java.time.Duration;
import java.util.Map;
import org.springframework.http.HttpStatus;

/** A failure the user should see. Rendered as a ProblemDetail by {@link GlobalExceptionHandler}. */
public class ApiException extends RuntimeException {

  private final HttpStatus status;
  private final ErrorCode code;

  /** Seconds for the Retry-After header, or null. Set for 429 RATE_LIMITED. */
  private final Long retryAfterSeconds;

  /** Per-field messages for a 400, like Bean Validation's, or null. */
  private Map<String, String> fieldErrors;

  public ApiException(HttpStatus status, ErrorCode code, String detail) {
    this(status, code, detail, null);
  }

  public ApiException(HttpStatus status, ErrorCode code, String detail, Long retryAfterSeconds) {
    super(detail);
    this.status = status;
    this.code = code;
    this.retryAfterSeconds = retryAfterSeconds;
  }

  /** A 400 VALIDATION_FAILED pointing at one field, for rules Bean Validation cannot check. */
  public static ApiException invalidField(String field, String message) {
    ApiException e =
        new ApiException(
            HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_FAILED, "Some fields need attention.");
    e.fieldErrors = Map.of(field, message);
    return e;
  }

  /**
   * A 429 RATE_LIMITED with a Retry-After of {@code wait}. The detail gets "Try again in N
   * minutes." appended, so the user knows how long.
   */
  public static ApiException rateLimited(String detail, Duration wait) {
    long seconds = Math.max(1, wait.toSeconds());
    long minutes = Math.max(1, (seconds + 59) / 60);
    String when = minutes == 1 ? "1 minute" : minutes + " minutes";
    return new ApiException(
        HttpStatus.TOO_MANY_REQUESTS,
        ErrorCode.RATE_LIMITED,
        detail + " Try again in " + when + ".",
        seconds);
  }

  public Map<String, String> getFieldErrors() {
    return fieldErrors;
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
