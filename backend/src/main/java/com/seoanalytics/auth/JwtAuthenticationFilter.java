package com.seoanalytics.auth;

import com.seoanalytics.exception.ApiException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

public class JwtAuthenticationFilter extends OncePerRequestFilter {
    private final JwtService jwtService;
    private final SupabaseJwtVerifier supabaseJwtVerifier;

    public JwtAuthenticationFilter(JwtService jwtService, SupabaseJwtVerifier supabaseJwtVerifier) {
        this.jwtService = jwtService;
        this.supabaseJwtVerifier = supabaseJwtVerifier;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            try {
                JwtService.Claims claims = jwtService.verify(header.substring(7));
                AuthPrincipal principal = new AuthPrincipal(claims.userId(), claims.email());
                var authentication = new UsernamePasswordAuthenticationToken(principal, null, List.of());
                SecurityContextHolder.getContext().setAuthentication(authentication);
            } catch (ApiException ignored) {
                SecurityContextHolder.clearContext();
                supabaseJwtVerifier.verify(header.substring(7)).ifPresent(claims -> {
                    AuthPrincipal principal = new AuthPrincipal(claims.userId(), claims.email(), true);
                    var authentication = new UsernamePasswordAuthenticationToken(principal, null, List.of());
                    SecurityContextHolder.getContext().setAuthentication(authentication);
                });
            }
        }
        chain.doFilter(request, response);
    }
}