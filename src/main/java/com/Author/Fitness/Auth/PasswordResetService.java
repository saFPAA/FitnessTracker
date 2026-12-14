package com.Author.Fitness.Auth;

import com.Author.Fitness.Auth.dto.ActionTokenType;
import com.Author.Fitness.Exception.InvalidEmailCodeException;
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

    private static final Duration RESET_TOKEN_LIFETIME = Duration.ofMinutes(10);

    private final LoginRateLimiter rateLimiter;
    private final UserRepository userRepository;
    private final EmailCodeService emailCodeService;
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
                .ifPresent(user -> emailCodeService.issue(user, ActionTokenType.PASSWORD_RESET));
    }

    @Transactional(noRollbackFor = InvalidEmailCodeException.class)
    public String verifyCode(String email, String code) {
        UserEntity user = userRepository.findByEmailAndEmailVerifiedTrue(email)
                .orElseThrow(InvalidEmailCodeException::new);
        emailCodeService.consume(user, ActionTokenType.PASSWORD_RESET, code);
        return actionTokenService.create(user, ActionTokenType.PASSWORD_RESET, RESET_TOKEN_LIFETIME);
    }

    @Transactional
    public void reset(String rawToken, String newPassword) {
        UserEntity user = actionTokenService.consumePasswordReset(rawToken);
        user.changePasswordHash(passwordEncoder.encode(newPassword));
        refreshTokenService.revokeAllForUser(user.getId());
    }
}
