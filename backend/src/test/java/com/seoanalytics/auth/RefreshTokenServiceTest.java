package com.seoanalytics.auth;

import com.seoanalytics.config.AuthProperties;
import com.seoanalytics.entity.auth.RefreshTokenEntity;
import com.seoanalytics.entity.auth.UserEntity;
import com.seoanalytics.exception.ApiException;
import com.seoanalytics.repository.auth.RefreshTokenRepository;
import com.seoanalytics.repository.auth.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RefreshTokenServiceTest {
    private final RefreshTokenRepository repository = mock(RefreshTokenRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final Map<String, RefreshTokenEntity> tokens = new ConcurrentHashMap<>();
    private final UserEntity user = new UserEntity(UUID.randomUUID(), "user@example.com", "user@example.com", "hash", Instant.now());
    private final RefreshTokenService service = new RefreshTokenService(repository, userRepository,
            new AuthProperties("", 15, 7, 60, new AuthProperties.RateLimit(5, 900, 5, 3600, 3, 3600),
                new AuthProperties.Supabase("", "", "", "")));

    @BeforeEach
    void wireInMemoryTokenRepository() {
        when(repository.save(any(RefreshTokenEntity.class))).thenAnswer(call -> {
            RefreshTokenEntity token = call.getArgument(0);
            tokens.put(token.getTokenHash(), token);
            return token;
        });
        when(repository.findByTokenHash(anyString())).thenAnswer(call -> Optional.ofNullable(tokens.get(call.getArgument(0))));
        when(repository.findByTokenHashForUpdate(anyString())).thenAnswer(call -> Optional.ofNullable(tokens.get(call.getArgument(0))));
        when(repository.findAllByFamilyId(any())).thenAnswer(call -> tokens.values().stream()
                .filter(token -> token.getFamilyId().equals(call.getArgument(0))).toList());
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
    }

    @Test
    void rotatesOpaqueTokensAndReuseRevokesTheirWholeFamily() {
        RefreshTokenService.Session first = service.issue(user);
        assertThat(tokens).containsKey(RefreshTokenService.hash(first.refreshToken()));
        assertThat(tokens).doesNotContainKey(first.refreshToken());

        RefreshTokenService.Session second = service.rotate(first.refreshToken());
        assertThat(second.refreshToken()).isNotEqualTo(first.refreshToken());
        assertThat(tokens.values()).hasSize(2).allMatch(token -> token.getFamilyId().equals(tokens.values().iterator().next().getFamilyId()));

        assertThatThrownBy(() -> service.rotate(first.refreshToken())).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> service.rotate(second.refreshToken())).isInstanceOf(ApiException.class);
        assertThat(tokens.values()).allMatch(token -> token.getRevokedAt() != null);
    }

    @Test
    void rejectsExpiredRefreshToken() {
        String expiredRaw = "expired-refresh-token";
        Instant now = Instant.now();
        RefreshTokenEntity expired = new RefreshTokenEntity(UUID.randomUUID(), user.getId(), UUID.randomUUID(),
                RefreshTokenService.hash(expiredRaw), now.minusSeconds(1), now.minusSeconds(2));
        tokens.put(expired.getTokenHash(), expired);

        assertThatThrownBy(() -> service.rotate(expiredRaw)).isInstanceOf(ApiException.class);
        assertThat(expired.getRevokedAt()).isNotNull();
    }
}