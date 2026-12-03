package com.group6.horizon.mail;

/** Sends one email or throws {@link EmailDeliveryException}. */
public interface EmailSender {

  void send(OutgoingEmail email);
}
