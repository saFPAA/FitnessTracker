package com.Author.Fitness.Email;

import com.Author.Fitness.Auth.ActionTokenService;
import com.Author.Fitness.Auth.dto.ActionTokenType;
import com.Author.Fitness.User.UserEntity;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.encrypt.TextEncryptor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;

@Service
@RequiredArgsConstructor
public class EmailOutboxService {

    private final ActionTokenService actionTokenService;
    private final TextEncryptor outboxEncryptor;
    private final JdbcTemplate jdbc;

    @Transactional
    public void enqueue(UserEntity user, ActionTokenType type, Duration lifetime) {
        Instant createdAt = Instant.now();
        String rawToken = actionTokenService.create(user, type, lifetime);

        jdbc.update("""
                INSERT INTO email_outbox
                    (user_id, recipient, type, encrypted_token, expires_at)
                VALUES (?, ?, ?, ?, ?)
                """,
                user.getId(),
                user.getEmail(),
                type.name(),
                outboxEncryptor.encrypt(rawToken),
                Timestamp.from(createdAt.plus(lifetime))
        );
    }

    @Transactional
    public void enqueueVerification(UserEntity user) {
        enqueue(user, ActionTokenType.EMAIL_VERIFICATION, Duration.ofHours(24));
    }
}