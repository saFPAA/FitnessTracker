package com.Author.Fitness.Auth;

import com.Author.Fitness.Auth.dto.ActionTokenType;
import com.Author.Fitness.Email.EmailOutboxService;
import com.Author.Fitness.Exception.InvalidEmailCodeException;
import com.Author.Fitness.User.UserEntity;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;

@Service
public class EmailCodeService {

    public static final Duration LIFETIME = Duration.ofMinutes(10);
    private static final int MAX_ATTEMPTS = 5;

    private final SecureRandom random = new SecureRandom();
    private final SecretKeySpec key;
    private final JdbcTemplate jdbc;
    private final EmailOutboxService outbox;
    private final ActionTokenRepository tokens;

    public EmailCodeService(@Value("${app.mail.outbox.secret}") String secret,
                            JdbcTemplate jdbc, EmailOutboxService outbox, ActionTokenRepository tokens) {
        this.key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        this.jdbc = jdbc;
        this.outbox = outbox;
        this.tokens = tokens;
    }

    public void issue(UserEntity user, ActionTokenType type) {
        String code = String.format(Locale.ROOT, "%06d", random.nextInt(1_000_000));
        Instant now = Instant.now();
        Instant expiresAt = now.plus(LIFETIME);
        tokens.invalidateUnused(user.getId(), type, now);
        jdbc.update("""
                INSERT INTO email_codes (user_id, type, code_mac, attempts_left, expires_at)
                VALUES (?, ?, ?, ?, ?)
                ON CONFLICT (user_id, type) DO UPDATE SET
                    code_mac = EXCLUDED.code_mac,
                    attempts_left = EXCLUDED.attempts_left,
                    expires_at = EXCLUDED.expires_at
                """, user.getId(), type.name(), mac(user, type, code), MAX_ATTEMPTS, Timestamp.from(expiresAt));
        outbox.enqueue(user, type, code, expiresAt);
    }

    public void consume(UserEntity user, ActionTokenType type, String code) {
        var matches = jdbc.query("""
                UPDATE email_codes SET attempts_left = attempts_left - 1
                WHERE user_id = ? AND type = ? AND attempts_left > 0 AND expires_at > clock_timestamp()
                RETURNING code_mac
                """, (rs, row) -> rs.getBytes(1), user.getId(), type.name());
        if (matches.isEmpty() || !MessageDigest.isEqual(matches.getFirst(), mac(user, type, code))) {
            throw new InvalidEmailCodeException();
        }
        jdbc.update("DELETE FROM email_codes WHERE user_id = ? AND type = ?", user.getId(), type.name());
    }

    private byte[] mac(UserEntity user, ActionTokenType type, String code) {
        String payload = "email-code:" + user.getId() + ":" + user.getTokenVersion() + ":"
                + type.name() + ":" + user.getEmail() + ":" + code;
        try {
            Mac mac = Mac.getInstance(key.getAlgorithm());
            mac.init(key);
            return mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Cannot authenticate email code", ex);
        }
    }
}
