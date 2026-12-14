package com.Author.Fitness.Email;

import com.Author.Fitness.Auth.dto.ActionTokenType;
import com.Author.Fitness.User.UserEntity;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.encrypt.TextEncryptor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;

@Service
@RequiredArgsConstructor
public class EmailOutboxService {

    private final TextEncryptor outboxEncryptor;
    private final JdbcTemplate jdbc;

    @Transactional
    public void enqueue(UserEntity user, ActionTokenType type, String code, Instant expiresAt) {
        jdbc.update("DELETE FROM email_outbox WHERE user_id = ? AND type = ?", user.getId(), type.name());

        jdbc.update("""
                INSERT INTO email_outbox
                    (user_id, recipient, type, encrypted_token, expires_at)
                VALUES (?, ?, ?, ?, ?)
                """,
                user.getId(),
                user.getEmail(),
                type.name(),
                outboxEncryptor.encrypt(code),
                Timestamp.from(expiresAt)
        );
    }
}
