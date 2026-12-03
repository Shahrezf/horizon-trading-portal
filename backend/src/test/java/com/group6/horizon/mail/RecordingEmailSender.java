package com.group6.horizon.mail;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/** Keeps sent emails in memory so tests can read the link. Never talks to a mail server. */
public class RecordingEmailSender implements EmailSender {

  private final List<OutgoingEmail> sent = new CopyOnWriteArrayList<>();
  private volatile boolean failing;

  @Override
  public void send(OutgoingEmail email) {
    if (failing) {
      throw new EmailDeliveryException("simulated outage", new RuntimeException());
    }
    sent.add(email);
  }

  public List<OutgoingEmail> sent() {
    return List.copyOf(sent);
  }

  public OutgoingEmail last() {
    return sent.getLast();
  }

  public void failNextSends(boolean failing) {
    this.failing = failing;
  }

  public void clear() {
    sent.clear();
    failing = false;
  }

  /** Import into a test to replace the real sender. */
  @TestConfiguration(proxyBeanMethods = false)
  public static class Config {

    @Bean
    @Primary
    RecordingEmailSender recordingEmailSender() {
      return new RecordingEmailSender();
    }
  }
}
