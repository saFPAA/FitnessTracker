package com.Author.Fitness.Email;

import com.Author.Fitness.Auth.dto.ActionTokenType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.encrypt.TextEncryptor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class EmailOutboxProcessor {

    private final JdbcTemplate jdbc;
    private final TextEncryptor outboxEncryptor;
    private final EmailService emailService;

    private record Job(
            long id,
            String recipient,
            ActionTokenType type,
            String encryptedToken,
            Instant expiresAt,
            int attempts
    ) {}

    @Transactional
    public boolean processNext() {
        List<Job> jobs = jdbc.query("""
                SELECT id, recipient, type, encrypted_token, expires_at, attempts
                FROM email_outbox
                WHERE next_attempt_at <= CURRENT_TIMESTAMP
                ORDER BY next_attempt_at, id
                LIMIT 1
                FOR UPDATE SKIP LOCKED
                """, (rs, rowNum) -> new Job(
                rs.getLong("id"),
                rs.getString("recipient"),
                ActionTokenType.valueOf(rs.getString("type")),
                rs.getString("encrypted_token"),
                rs.getTimestamp("expires_at").toInstant(),
                rs.getInt("attempts")
        ));

        if (jobs.isEmpty()) {
            return false;
        }

        Job job = jobs.getFirst();

        if (!job.expiresAt().isAfter(Instant.now())) {
            delete(job.id());
            return true;
        }

        try {
            String token = outboxEncryptor.decrypt(job.encryptedToken());

            if (token.matches("[0-9]{6}")) {
                String subject = switch (job.type()) {
                    case EMAIL_VERIFICATION -> "Подтверждение почты";
                    case PASSWORD_RESET -> "Сброс пароля";
                };
                emailService.sendCode(job.recipient(), subject, token);
            } else {
                // В очереди до обновления могли остаться письма со ссылками.
                switch (job.type()) {
                    case EMAIL_VERIFICATION -> emailService.sendVerificationEmail(job.recipient(), token);
                    case PASSWORD_RESET -> emailService.sendPasswordResetEmail(job.recipient(), token);
                }
            }
        } catch (RuntimeException e) {
            // повтор через 1 2 4 8, затем максимум через 15 минут
            int delayMinutes = Math.min(15, 1 << Math.min(job.attempts(), 4));

            jdbc.update("""
                    UPDATE email_outbox
                    SET attempts = attempts + 1,
                        next_attempt_at = LEAST(
                            expires_at,
                            CURRENT_TIMESTAMP + (? * INTERVAL '1 minute')
                        )
                    WHERE id = ?
                    """, delayMinutes, job.id());

            log.warn("Email job {} failed on attempt {} ({})",
                    job.id(), job.attempts() + 1, e.getClass().getSimpleName());
            return true;
        }

        delete(job.id());
        return true;
    }

    private void delete(long id) {
        jdbc.update("DELETE FROM email_outbox WHERE id = ?", id);
    }
}
