package com.Author.Fitness.Auth;

import com.Author.Fitness.Auth.dto.ActionTokenType;
import com.Author.Fitness.Exception.InvalidActionTokenException;
import com.Author.Fitness.User.UserEntity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ActionTokenServiceTest {

    private static final String RAW_TOKEN = "A".repeat(43);
    private static final String TOKEN_HASH = hash(RAW_TOKEN);

    @Mock
    private ActionTokenRepository repository;

    @InjectMocks
    private ActionTokenService service;

    @ParameterizedTest
    @EnumSource(ActionTokenType.class)
    void createStoresHashAndReturnsUrlSafeSecret(ActionTokenType type) {
        UserEntity user = UserEntity.builder().id(1L).build();
        Duration lifetime = Duration.ofHours(24);
        Instant before = Instant.now();

        String rawToken = service.create(user, type, lifetime);

        Instant after = Instant.now();
        ArgumentCaptor<ActionTokenEntity> captor = ArgumentCaptor.forClass(ActionTokenEntity.class);
        verify(repository).save(captor.capture());
        ActionTokenEntity saved = captor.getValue();
        assertThat(rawToken).matches("[A-Za-z0-9_-]{43}");
        assertThat(saved.getTokenHash()).isEqualTo(hash(rawToken)).isNotEqualTo(rawToken);
        assertThat(saved.getUser()).isSameAs(user);
        assertThat(saved.getType()).isEqualTo(type);
        assertThat(saved.getUsedAt()).isNull();
        assertThat(saved.getExpiresAt()).isBetween(before.plus(lifetime), after.plus(lifetime));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(longs = {0, -1})
    void createRejectsInvalidLifetime(Long seconds) {
        Duration lifetime = seconds == null ? null : Duration.ofSeconds(seconds);

        assertThatIllegalArgumentException().isThrownBy(() -> service.create(
                UserEntity.builder().id(1L).build(), ActionTokenType.EMAIL_VERIFICATION, lifetime));

        verifyNoInteractions(repository);
    }

    @ParameterizedTest
    @EnumSource(ActionTokenType.class)
    void consumeMarksTokenUsedAndRejectsSecondUse(ActionTokenType type) {
        ActionTokenEntity stored = storedToken(type, Instant.now().plusSeconds(3600));
        when(repository.findForUpdate(TOKEN_HASH, type)).thenReturn(Optional.of(stored));
        Instant before = Instant.now();

        Long userId = service.consume(RAW_TOKEN, type);

        assertThat(userId).isEqualTo(1L);
        assertThat(stored.getUsedAt()).isBetween(before, Instant.now());
        Instant usedAt = stored.getUsedAt();
        assertThatThrownBy(() -> service.consume(RAW_TOKEN, type))
                .isInstanceOf(InvalidActionTokenException.class);
        assertThat(stored.getUsedAt()).isEqualTo(usedAt);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"short", "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA!",
            "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA"})
    void consumeRejectsMalformedTokenWithoutDatabaseAccess(String rawToken) {
        assertThatThrownBy(() -> service.consume(rawToken, ActionTokenType.EMAIL_VERIFICATION))
                .isInstanceOf(InvalidActionTokenException.class);

        verifyNoInteractions(repository);
    }

    @Test
    void consumeRejectsUnknownToken() {
        when(repository.findForUpdate(TOKEN_HASH, ActionTokenType.EMAIL_VERIFICATION))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.consume(RAW_TOKEN, ActionTokenType.EMAIL_VERIFICATION))
                .isInstanceOf(InvalidActionTokenException.class);
    }

    @Test
    void consumePassesExpectedPurposeToLookup() {
        when(repository.findForUpdate(TOKEN_HASH, ActionTokenType.PASSWORD_RESET))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.consume(RAW_TOKEN, ActionTokenType.PASSWORD_RESET))
                .isInstanceOf(InvalidActionTokenException.class);
        verify(repository).findForUpdate(TOKEN_HASH, ActionTokenType.PASSWORD_RESET);
        verifyNoMoreInteractions(repository);
    }

    @Test
    void consumeRejectsExpiredTokenWithoutMarkingItUsed() {
        ActionTokenEntity stored = storedToken(
                ActionTokenType.EMAIL_VERIFICATION, Instant.now().minusSeconds(60));
        when(repository.findForUpdate(TOKEN_HASH, ActionTokenType.EMAIL_VERIFICATION))
                .thenReturn(Optional.of(stored));

        assertThatThrownBy(() -> service.consume(RAW_TOKEN, ActionTokenType.EMAIL_VERIFICATION))
                .isInstanceOf(InvalidActionTokenException.class);
        assertThat(stored.getUsedAt()).isNull();
    }

    private ActionTokenEntity storedToken(ActionTokenType type, Instant expiresAt) {
        return ActionTokenEntity.builder()
                .user(UserEntity.builder().id(1L).build())
                .tokenHash(TOKEN_HASH)
                .type(type)
                .expiresAt(expiresAt)
                .build();
    }

    private static String hash(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new AssertionError(e);
        }
    }
}
