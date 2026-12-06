package com.seoanalytics.support;

import com.seoanalytics.auth.JwtService;
import com.seoanalytics.entity.auth.UserEntity;
import com.seoanalytics.repository.auth.UserRepository;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Mints verified users + Bearer tokens for MockMvc product-API tests after JWT lockdown.
 */
@Component
public class TestAuthSupport {
    private static final AtomicInteger SEQUENCE = new AtomicInteger(1);

    private final UserRepository users;
    private final JwtService jwtService;

    public TestAuthSupport(UserRepository users, JwtService jwtService) {
        this.users = users;
        this.jwtService = jwtService;
    }

    public AuthenticatedUser createVerifiedUser() {
        String email = "api-user-" + SEQUENCE.getAndIncrement() + "@example.com";
        Instant now = Instant.now();
        UserEntity user = users.save(new UserEntity(
                UUID.randomUUID(),
                email,
                email.toLowerCase(),
                "$argon2id$v=19$m=65536,t=3,p=1$dGVzdHNhbHQ$dGVzdGhhc2g",
                now,
                true));
        String accessToken = jwtService.createAccessToken(user);
        return new AuthenticatedUser(user, accessToken);
    }

    public RequestPostProcessor bearer(AuthenticatedUser user) {
        return request -> {
            request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer " + user.accessToken());
            return request;
        };
    }

    public record AuthenticatedUser(UserEntity user, String accessToken) { }
}
