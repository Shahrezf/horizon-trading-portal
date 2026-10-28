package com.group6.horizon.config;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.time.Clock;
import java.util.Base64;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

/** HS256 access-token signing from {@code JWT_SIGNING_KEY}, BCrypt passwords (FR-01, NFR-01). */
@Configuration
@EnableConfigurationProperties(AuthProperties.class)
public class JwtConfig {

  /** HS256 needs a key of at least 256 bits. */
  private static final int MIN_KEY_BYTES = 32;

  @Bean
  JwtEncoder jwtEncoder(AuthProperties properties) {
    return new NimbusJwtEncoder(new ImmutableSecret<>(signingKey(properties)));
  }

  @Bean
  JwtDecoder jwtDecoder(AuthProperties properties) {
    NimbusJwtDecoder decoder =
        NimbusJwtDecoder.withSecretKey(signingKey(properties))
            .macAlgorithm(MacAlgorithm.HS256)
            .build();
    // Set explicitly (CVE-2026-22748) so expiry is always enforced
    decoder.setJwtValidator(JwtValidators.createDefault());
    return decoder;
  }

  @Bean
  PasswordEncoder passwordEncoder() {
    return new BCryptPasswordEncoder();
  }

  @Bean
  Clock clock() {
    return Clock.systemUTC();
  }

  private static SecretKey signingKey(AuthProperties properties) {
    byte[] bytes;
    try {
      bytes = Base64.getDecoder().decode(properties.signingKey().trim());
    } catch (IllegalArgumentException e) {
      throw new IllegalStateException(
          "JWT_SIGNING_KEY must be base64 (generate with: openssl rand -base64 48)", e);
    }
    if (bytes.length < MIN_KEY_BYTES) {
      throw new IllegalStateException(
          "JWT_SIGNING_KEY must decode to at least 32 bytes (generate with: openssl rand -base64 48)");
    }
    return new SecretKeySpec(bytes, "HmacSHA256");
  }
}
