package com.group6.horizon.mail;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import java.nio.charset.StandardCharsets;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;

/** Sends through {@code spring.mail.*}. Locally that is Mailpit, so nothing leaves the machine. */
public class SmtpEmailSender implements EmailSender {

  private final JavaMailSender mailSender;
  private final MailProperties properties;

  public SmtpEmailSender(JavaMailSender mailSender, MailProperties properties) {
    this.mailSender = mailSender;
    this.properties = properties;
  }

  @Override
  public void send(OutgoingEmail email) {
    try {
      MimeMessage message = mailSender.createMimeMessage();
      MimeMessageHelper helper =
          new MimeMessageHelper(
              message, MimeMessageHelper.MULTIPART_MODE_MIXED, StandardCharsets.UTF_8.name());
      helper.setFrom(properties.from());
      if (properties.hasReplyTo()) {
        helper.setReplyTo(properties.replyTo());
      }
      helper.setTo(email.to());
      helper.setSubject(email.subject());
      helper.setText(email.text(), email.html());
      mailSender.send(message);
    } catch (MessagingException | MailException e) {
      throw new EmailDeliveryException("SMTP send failed", e);
    }
  }
}
