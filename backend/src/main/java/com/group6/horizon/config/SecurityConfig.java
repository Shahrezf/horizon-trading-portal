package com.group6.horizon.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;

/**
 * Baseline security: deny by default, CSRF on every state-changing request (NFR-02), no server-side
 * session. The JWT access/refresh cookie filter is added by T7 (FR-01, NFR-01, NFR-03).
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

  /** Endpoints reachable without a session. Everything else returns 401. */
  private static final String[] PUBLIC_GET = {
    "/api/v1/health", "/api/v1/auth/csrf", "/actuator/health", "/actuator/health/**"
  };

  private static final String[] PUBLIC_POST = {"/api/v1/auth/register", "/api/v1/auth/login"};

  private static final String[] API_DOCS = {
    "/v3/api-docs", "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html"
  };

  @Value("${app.security.secure-cookies:true}")
  private boolean secureCookies;

  @Bean
  SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
    // The CSRF cookie is the one cookie JavaScript may read: the frontend copies it into the
    // X-XSRF-TOKEN header. Auth tokens themselves stay HttpOnly (NFR-01).
    CookieCsrfTokenRepository csrfRepository = CookieCsrfTokenRepository.withHttpOnlyFalse();
    csrfRepository.setCookieCustomizer(cookie -> cookie.secure(secureCookies).sameSite("Lax"));

    http.csrf(
            csrf ->
                csrf.csrfTokenRepository(csrfRepository)
                    .csrfTokenRequestHandler(new CsrfTokenRequestAttributeHandler()))
        .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .httpBasic(AbstractHttpConfigurer::disable)
        .formLogin(AbstractHttpConfigurer::disable)
        .logout(AbstractHttpConfigurer::disable)
        .exceptionHandling(
            e -> e.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
        .authorizeHttpRequests(
            auth ->
                auth.requestMatchers(HttpMethod.GET, PUBLIC_GET)
                    .permitAll()
                    .requestMatchers(HttpMethod.POST, PUBLIC_POST)
                    .permitAll()
                    .requestMatchers(API_DOCS)
                    .permitAll()
                    .anyRequest()
                    .authenticated());
    return http.build();
  }
}
