package com.group6.horizon;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/** Boots the full app against a real database, so every Flyway migration must apply cleanly. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class HorizonApplicationTests {

  @Test
  void contextLoadsAndMigrationsApply() {}
}
