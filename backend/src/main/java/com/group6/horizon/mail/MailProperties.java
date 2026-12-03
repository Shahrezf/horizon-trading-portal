package com.group6.horizon.mail;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * {@code app.mail.*}. {@code provider} is {@code smtp} (local Mailpit, configured by {@code
 * spring.mail.*}) or {@code resend} (deployed, needs {@code RESEND_API_KEY}).
 */
@Validated
@ConfigurationProperties(prefix = "app.mail")
public record MailProperties(
    @NotNull Provider provider,
    @NotBlank String from,
    String replyTo,
    @Valid @NotNull Resend resend) {

  public enum Provider {
    SMTP,
    RESEND
  }

  public record Resend(@NotBlank String baseUrl, String apiKey) {}

  public boolean hasReplyTo() {
    return replyTo != null && !replyTo.isBlank();
  }
}
