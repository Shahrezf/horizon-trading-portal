package com.group6.horizon.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.group6.horizon.audit.AuditLogService;
import com.group6.horizon.auth.TokenService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;

/**
 * Deny by default, CSRF on every state-changing request (NFR-02), no server-side session. Requests
 * authenticate with the HS256 access JWT in the HttpOnly {@code hz_access} cookie (FR-01, NFR-01);
 * refresh and logout are authenticated by the refresh cookie instead (NFR-03).
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

  /** Endpoints reachable without a session. Everything else returns 401. */
  private static final String[] PUBLIC_GET = {
    "/api/v1/health", "/api/v1/auth/csrf", "/actuator/health", "/actuator/health/**"
  };

  private static final String[] PUBLIC_POST = {
    "/api/v1/auth/register",
    "/api/v1/auth/login",
    "/api/v1/auth/refresh",
    "/api/v1/auth/logout",
    // The emailed link may be opened in another browser, so the token alone authenticates it.
    // Resending (/auth/verify-email/resend) needs a session and is not listed here.
    "/api/v1/auth/verify-email",
    // Forgot password (F4): signed out by definition. The emailed token authenticates the reset.
    "/api/v1/auth/password/forgot",
    "/api/v1/auth/password/reset"
  };

  /** Public only while springdoc serves them (local dev). Otherwise denied like any other path. */
  private static final String[] API_DOCS = {
    "/v3/api-docs", "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html"
  };

  @Value("${app.security.secure-cookies:true}")
  private boolean secureCookies;

  @Value("${springdoc.api-docs.enabled:false}")
  private boolean apiDocsEnabled;

  @Bean
  SecurityFilterChain securityFilterChain(
      HttpSecurity http, ObjectMapper objectMapper, AuditLogService audit) throws Exception {
    // The CSRF cookie is the one cookie JavaScript may read: the frontend copies it into the
    // X-XSRF-TOKEN header. Auth tokens themselves stay HttpOnly (NFR-01).
    CookieCsrfTokenRepository csrfRepository = CookieCsrfTokenRepository.withHttpOnlyFalse();
    csrfRepository.setCookieCustomizer(cookie -> cookie.secure(secureCookies).sameSite("Lax"));

    AuthenticationEntryPoint entryPoint = new ProblemDetailAuthenticationEntryPoint(objectMapper);
    AccessDeniedHandler accessDenied = new ProblemDetailAccessDeniedHandler(objectMapper, audit);

    // CSRF is our own filter, not http.csrf(). The resource server switches CSRF off for any
    // request whose bearer token resolves, and ours resolves from the hz_access cookie, so with
    // http.csrf() every signed-in POST skipped the check (NFR-02). The browser sends that cookie
    // on its own, which is exactly what CSRF protection is for. This filter checks every
    // state-changing request, signed in or not, and the frontend already sends X-XSRF-TOKEN.
    // It also avoids CsrfAuthenticationStrategy, which deleted XSRF-TOKEN on each stateless
    // "login" and broke the next POST.
    CsrfFilter csrfFilter = new CsrfFilter(csrfRepository);
    csrfFilter.setRequestHandler(new CsrfTokenRequestAttributeHandler());
    csrfFilter.setAccessDeniedHandler(accessDenied);

    http.csrf(AbstractHttpConfigurer::disable)
        .addFilter(csrfFilter)
        .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .httpBasic(AbstractHttpConfigurer::disable)
        .formLogin(AbstractHttpConfigurer::disable)
        .logout(AbstractHttpConfigurer::disable)
        .exceptionHandling(
            e -> e.authenticationEntryPoint(entryPoint).accessDeniedHandler(accessDenied))
        .oauth2ResourceServer(
            oauth ->
                oauth
                    .bearerTokenResolver(new CookieBearerTokenResolver())
                    .authenticationEntryPoint(entryPoint)
                    .accessDeniedHandler(accessDenied)
                    .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter())))
        .authorizeHttpRequests(
            auth -> {
              auth.requestMatchers(HttpMethod.GET, PUBLIC_GET)
                  .permitAll()
                  .requestMatchers(HttpMethod.POST, PUBLIC_POST)
                  .permitAll();
              // Admin tools (FR-12). A trader gets 403, audited as FORBIDDEN (TC028)
              auth.requestMatchers("/api/v1/admin/**").hasRole("ADMIN");
              if (apiDocsEnabled) {
                auth.requestMatchers(HttpMethod.GET, API_DOCS).permitAll();
              }
              auth.anyRequest().authenticated();
            });
    return http.build();
  }

  /** The JWT {@code role} claim becomes a {@code ROLE_TRADER} / {@code ROLE_ADMIN} authority. */
  private static JwtAuthenticationConverter jwtAuthenticationConverter() {
    JwtGrantedAuthoritiesConverter authorities = new JwtGrantedAuthoritiesConverter();
    authorities.setAuthoritiesClaimName(TokenService.ROLE_CLAIM);
    authorities.setAuthorityPrefix("ROLE_");
    JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
    converter.setJwtGrantedAuthoritiesConverter(authorities);
    return converter;
  }
}
