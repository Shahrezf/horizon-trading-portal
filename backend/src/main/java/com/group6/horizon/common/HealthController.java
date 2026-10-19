package com.group6.horizon.common;

import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Public liveness check used by the frontend proxy test and by Render health checks. */
@RestController
@RequestMapping("/api/v1")
public class HealthController {

  @GetMapping("/health")
  public Map<String, String> health() {
    return Map.of("status", "UP", "service", "horizon-backend", "apiVersion", "v1");
  }
}
