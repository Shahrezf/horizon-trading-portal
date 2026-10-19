package com.group6.horizon;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** Entry point for the Horizon backend: the single gateway to the database and external APIs. */
@SpringBootApplication
public class HorizonApplication {

  public static void main(String[] args) {
    SpringApplication.run(HorizonApplication.class, args);
  }
}
