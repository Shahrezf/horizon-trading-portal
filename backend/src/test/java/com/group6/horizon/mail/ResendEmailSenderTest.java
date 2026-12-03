package com.group6.horizon.mail;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/** The Resend HTTPS sender: request shape, retries on 5xx, no retry on other 4xx. */
class ResendEmailSenderTest {

  private static final MailProperties PROPERTIES =
      new MailProperties(
          MailProperties.Provider.RESEND,
          "Horizon <no-reply@horizon.example>",
          "help@example.com",
          new MailProperties.Resend("https://api.resend.test", "re_test_key"));

  private static final OutgoingEmail EMAIL =
      new OutgoingEmail("ada@example.com", "Subject", "<p>Hi</p>", "Hi", "email-verification/1");

  private MockRestServiceServer server;
  private ResendEmailSender sender;

  @BeforeEach
  void setUp() {
    RestClient.Builder builder = RestClient.builder();
    server = MockRestServiceServer.bindTo(builder).build();
    sender = new ResendEmailSender(builder, PROPERTIES, Duration.ZERO);
  }

  @Test
  void postsTheEmailWithKeyIdempotencyKeyAndReplyTo() {
    server
        .expect(requestTo("https://api.resend.test/emails"))
        .andExpect(method(HttpMethod.POST))
        .andExpect(header("Authorization", "Bearer re_test_key"))
        .andExpect(header("Idempotency-Key", "email-verification/1"))
        .andExpect(
            content()
                .json(
                    """
                    {"from": "Horizon <no-reply@horizon.example>", "to": ["ada@example.com"],
                     "subject": "Subject", "html": "<p>Hi</p>", "text": "Hi",
                     "reply_to": "help@example.com"}
                    """))
        .andRespond(withSuccess("{\"id\":\"abc\"}", MediaType.APPLICATION_JSON));

    sender.send(EMAIL);
    server.verify();
  }

  @Test
  void retriesServerErrorsThenSucceeds() {
    server.expect(requestTo("https://api.resend.test/emails")).andRespond(withServerError());
    server
        .expect(requestTo("https://api.resend.test/emails"))
        .andRespond(withSuccess("{\"id\":\"abc\"}", MediaType.APPLICATION_JSON));

    sender.send(EMAIL);
    server.verify();
  }

  @Test
  void givesUpAfterThreeServerErrors() {
    server
        .expect(
            ExpectedCount.times(ResendEmailSender.MAX_ATTEMPTS),
            requestTo("https://api.resend.test/emails"))
        .andRespond(withServerError());

    assertThatThrownBy(() -> sender.send(EMAIL)).isInstanceOf(EmailDeliveryException.class);
    server.verify();
  }

  @Test
  void doesNotRetryAClientError() {
    server
        .expect(ExpectedCount.once(), requestTo("https://api.resend.test/emails"))
        .andRespond(withStatus(HttpStatus.UNPROCESSABLE_ENTITY));

    assertThatThrownBy(() -> sender.send(EMAIL))
        .isInstanceOf(EmailDeliveryException.class)
        .hasMessageContaining("422");
    server.verify();
  }

  @Test
  void refusesToStartWithoutAnApiKey() {
    MailProperties noKey =
        new MailProperties(
            MailProperties.Provider.RESEND,
            "Horizon <no-reply@horizon.example>",
            null,
            new MailProperties.Resend("https://api.resend.test", ""));
    assertThatThrownBy(() -> new ResendEmailSender(RestClient.builder(), noKey, Duration.ZERO))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("RESEND_API_KEY");
  }
}
