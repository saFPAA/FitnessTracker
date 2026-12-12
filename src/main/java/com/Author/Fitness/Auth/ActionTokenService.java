package com.Author.Fitness.Auth;

import com.Author.Fitness.Auth.dto.ActionTokenType;
import com.Author.Fitness.Exception.InvalidActionTokenException;
import com.Author.Fitness.User.UserEntity;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;

@Service
@RequiredArgsConstructor
public class ActionTokenService {

    private final ActionTokenRepository repository;
    private final SecureRandom secureRandom = new SecureRandom();

    @Transactional
    public String create(
            UserEntity user,
            ActionTokenType type,
            Duration lifetime
    ) {
        if (lifetime == null || lifetime.isZero() || lifetime.isNegative()) {
            throw new IllegalArgumentException(
                    "Token lifetime must be positive"
            );
        }

        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);

        String rawToken = Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(bytes);

        ActionTokenEntity entity = ActionTokenEntity.builder()
                .tokenHash(hash(rawToken))
                .user(user)
                .type(type)
                .expiresAt(Instant.now().plus(lifetime))
                .build();

        repository.save(entity);

        return rawToken;
    }

    @Transactional
    public Long consume(String rawToken, ActionTokenType expectedType) {
        // 32 случайных байта дают 43 символа Base64 URL без padding
        if (rawToken == null
                || !rawToken.matches("[A-Za-z0-9_-]{43}")) {
            throw new InvalidActionTokenException();
        }

        ActionTokenEntity entity = repository.findForUpdate(
                hash(rawToken),
                expectedType
        ).orElseThrow(InvalidActionTokenException::new);

        Instant now = Instant.now();

        if (entity.getUsedAt() != null
                || !entity.getExpiresAt().isAfter(now)) {
            throw new InvalidActionTokenException();
        }

        entity.setUsedAt(now);

        return entity.getUser().getId();
    }

    @Transactional
    public UserEntity consumePasswordReset(String rawToken) {
        if (rawToken == null || !rawToken.matches("[A-Za-z0-9_-]{43}")) {
            throw new InvalidActionTokenException();
        }

        ActionTokenType type = ActionTokenType.PASSWORD_RESET;

        UserEntity user = repository.findOwnerForUpdate(
                hash(rawToken), type, Instant.now()
        ).orElseThrow(InvalidActionTokenException::new);

        consume(rawToken, type);
        repository.invalidateUnused(user.getId(), type, Instant.now());

        return user;
    }

    private String hash(String rawToken) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");

            byte[] hashed = digest.digest(
                    rawToken.getBytes(StandardCharsets.UTF_8)
            );

            return HexFormat.of().formatHex(hashed);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is unavailable", e);
        }
    }
}