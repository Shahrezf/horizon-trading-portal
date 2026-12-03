package com.group6.horizon.mail;

/** The email could not be handed to the mail server or provider. */
public class EmailDeliveryException extends RuntimeException {

  public EmailDeliveryException(String message, Throwable cause) {
    super(message, cause);
  }
}
