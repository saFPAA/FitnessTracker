package com.Author.Fitness.Auth;

import com.Author.Fitness.Auth.dto.ActionTokenType;
import com.Author.Fitness.Email.EmailOutboxService;
import com.Author.Fitness.Exception.TooManyAttemptsException;
import com.Author.Fitness.Security.LoginRateLimiter;
import com.Author.Fitness.User.UserEntity;
import com.Author.Fitness.User.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;

@Service
@RequiredArgsConstructor
public class PasswordResetService {

    private static final Duration RESET_LINK_LIFETIME = Duration.ofMinutes(20);

    private final LoginRateLimiter rateLimiter;
    private final UserRepository userRepository;
    private final EmailOutboxService emailOutboxService;
    private final ActionTokenService actionTokenService;
    private final PasswordEncoder passwordEncoder;
    private final RefreshTokenService refreshTokenService;

    @Transactional
    public void requestReset(String email, String clientIp) {
        Duration wait = rateLimiter.acquirePasswordResetEmailAttempt(email, clientIp);
        if (!wait.isZero()) {
            throw new TooManyAttemptsException(wait);
        }

        userRepository.findByEmailAndEmailVerifiedTrue(email)
                .ifPresent(user -> emailOutboxService.enqueue(
                        user,
                        ActionTokenType.PASSWORD_RESET,
                        RESET_LINK_LIFETIME
                ));
    }

    @Transactional
    public void reset(String rawToken, String newPassword) {
        UserEntity user = actionTokenService.consumePasswordReset(rawToken);
        user.changePasswordHash(passwordEncoder.encode(newPassword));
        refreshTokenService.revokeAllForUser(user.getId());
    }
}
