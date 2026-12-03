package com.group6.horizon.mail;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * Sends through the Resend HTTPS API ({@code POST /emails}). Used when deployed: Render's free tier
 * blocks outbound SMTP ports, but HTTPS works. Network errors, 429 and 5xx are retried with
 * backoff; any other 4xx (bad key, unverified domain) fails at once. The idempotency key makes a
 * retry safe: Resend sends at most one email per key.
 */
public class ResendEmailSender implements EmailSender {

  static final int MAX_ATTEMPTS = 3;

  private final RestClient client;
  private final MailProperties properties;
  private final Duration backoff;

  public ResendEmailSender(
      RestClient.Builder builder, MailProperties properties, Duration backoff) {
    String apiKey = properties.resend().apiKey();
    if (apiKey == null || apiKey.isBlank()) {
      throw new IllegalStateException("app.mail.provider=resend needs RESEND_API_KEY");
    }
    this.client =
        builder
            .baseUrl(properties.resend().baseUrl())
            .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
            .build();
    this.properties = properties;
    this.backoff = backoff;
  }

  @Override
  public void send(OutgoingEmail email) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("from", properties.from());
    body.put("to", List.of(email.to()));
    body.put("subject", email.subject());
    body.put("html", email.html());
    body.put("text", email.text());
    if (properties.hasReplyTo()) {
      body.put("reply_to", properties.replyTo());
    }

    RuntimeException last = null;
    for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
      try {
        client
            .post()
            .uri("/emails")
            .contentType(MediaType.APPLICATION_JSON)
            .header("Idempotency-Key", email.idempotencyKey())
            .body(body)
            .retrieve()
            .toBodilessEntity();
        return;
      } catch (RestClientResponseException e) {
        int status = e.getStatusCode().value();
        if (status != 429 && status < 500) {
          throw new EmailDeliveryException("Resend rejected the email: HTTP " + status, e);
        }
        last = e;
      } catch (ResourceAccessException e) {
        last = e;
      }
      if (attempt < MAX_ATTEMPTS) {
        pause(backoff.multipliedBy(attempt));
      }
    }
    throw new EmailDeliveryException(
        "Resend send failed after " + MAX_ATTEMPTS + " attempts", last);
  }

  private static void pause(Duration duration) {
    try {
      Thread.sleep(duration);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new EmailDeliveryException("Interrupted while retrying", e);
    }
  }
}
