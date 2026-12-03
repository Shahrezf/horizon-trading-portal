package com.group6.horizon.mail;

import java.time.Duration;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.web.client.RestClient;

/** Picks the {@link EmailSender} from {@code app.mail.provider}. */
@Configuration
@EnableConfigurationProperties(MailProperties.class)
public class MailConfig {

  @Bean
  EmailSender emailSender(
      MailProperties properties,
      ObjectProvider<JavaMailSender> javaMailSender,
      RestClient.Builder restClientBuilder) {
    return switch (properties.provider()) {
      case SMTP -> new SmtpEmailSender(javaMailSender.getObject(), properties);
      case RESEND -> {
        SimpleClientHttpRequestFactory timeouts = new SimpleClientHttpRequestFactory();
        timeouts.setConnectTimeout(Duration.ofSeconds(5));
        timeouts.setReadTimeout(Duration.ofSeconds(10));
        yield new ResendEmailSender(
            restClientBuilder.clone().requestFactory(timeouts), properties, Duration.ofMillis(500));
      }
    };
  }
}
