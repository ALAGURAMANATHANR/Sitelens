package com.seoanalytics.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.seoanalytics.auth.JwtAuthenticationFilter;
import com.seoanalytics.auth.JwtService;
import com.seoanalytics.auth.SupabaseJwtVerifier;
import com.seoanalytics.dto.ApiErrorResponse;
import com.seoanalytics.exception.ErrorCode;
import jakarta.servlet.Filter;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;

@Configuration
@EnableWebSecurity
public class SecurityConfig {
    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, JwtAuthenticationFilter jwtFilter,
                                            ObjectMapper objectMapper) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .cors(Customizer.withDefaults())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(errors -> errors.authenticationEntryPoint((request, response, exception) -> {
                    response.setStatus(ErrorCode.AUTHENTICATION_REQUIRED.status().value());
                    response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                    ApiErrorResponse body = ApiErrorResponse.of(ErrorCode.AUTHENTICATION_REQUIRED.name(),
                            "Authentication is required.", request.getRequestURI(), null);
                    objectMapper.writeValue(response.getOutputStream(), body);
                }))
                .authorizeHttpRequests(authorize -> authorize
                        // Ops / CORS preflight — never require a session.
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers("/api/health").permitAll()
                        // Public auth entry points (refresh uses HttpOnly cookie).
                        .requestMatchers("/api/auth/register", "/api/auth/login", "/api/auth/refresh",
                                "/api/auth/logout", "/api/auth/password-reset/request",
                                "/api/auth/password-reset/confirm", "/api/auth/verify-email",
                                "/api/auth/verify-email/resend", "/api/auth/google").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/auth/me").authenticated()
                        .requestMatchers("/api/auth/**").denyAll()
                        // Product SEO APIs require a valid access JWT (or Supabase Google JWT).
                        .anyRequest().authenticated())
                .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    JwtAuthenticationFilter jwtAuthenticationFilter(JwtService jwtService, SupabaseJwtVerifier supabaseJwtVerifier) {
        return new JwtAuthenticationFilter(jwtService, supabaseJwtVerifier);
    }

    @Bean
    JwtDecoder supabaseJwtDecoder(AuthProperties properties) {
        String jwksUrl = properties.supabase().jwksUrl();
        String supabaseUrl = properties.supabase().url();
        if (jwksUrl == null || jwksUrl.isBlank() || supabaseUrl == null || supabaseUrl.isBlank()) {
            // Local/dev without Supabase: email/password JWT still works; Google path stays off.
            return token -> {
                throw new JwtException("Supabase JWT verification is not configured.");
            };
        }
        String issuer = supabaseUrl.replaceAll("/+$", "") + "/auth/v1";
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(jwksUrl)
            .jwsAlgorithms(algorithms -> {
                algorithms.add(SignatureAlgorithm.ES256);
                algorithms.add(SignatureAlgorithm.RS256);
            })
            .build();
        OAuth2TokenValidator<Jwt> audienceValidator = jwt -> {
            Object audience = jwt.getClaims().get("aud");
            boolean accepted = "authenticated".equals(audience)
                || audience instanceof Collection<?> values && values.contains("authenticated");
            return accepted
                ? org.springframework.security.oauth2.core.OAuth2TokenValidatorResult.success()
                : org.springframework.security.oauth2.core.OAuth2TokenValidatorResult.failure(
                    new org.springframework.security.oauth2.core.OAuth2Error("invalid_token",
                        "Token audience must include authenticated.", null));
        };
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(issuer), audienceValidator));
        return decoder;
    }

    @Bean
    FilterRegistrationBean<Filter> disableJwtServletRegistration(JwtAuthenticationFilter filter) {
        FilterRegistrationBean<Filter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    UserDetailsService noDefaultUserDetailsService() {
        return username -> { throw new UsernameNotFoundException("Password authentication is not configured."); };
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource(AppProperties properties) {
        CorsConfiguration cors = new CorsConfiguration();
        cors.setAllowedOrigins(List.of(properties.allowedOriginsArray()));
        cors.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        cors.setAllowedHeaders(List.of(HttpHeaders.AUTHORIZATION, HttpHeaders.CONTENT_TYPE, "X-CSRF-TOKEN"));
        cors.setAllowCredentials(true);
        cors.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", cors);
        return source;
    }
}