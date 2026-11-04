package com.group6.horizon;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Boots the full app against a real database, so every Flyway migration must apply cleanly. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class HorizonApplicationTests {

  @DynamicPropertySource
  static void authKey(DynamicPropertyRegistry registry) {
    TestAuthKey.register(registry);
  }

  @Test
  void contextLoadsAndMigrationsApply() {}
}
