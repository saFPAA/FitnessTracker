package com.Author.Fitness.Auth;

import com.Author.Fitness.Auth.dto.ActionTokenType;
import com.Author.Fitness.Exception.InvalidActionTokenException;
import com.Author.Fitness.User.UserEntity;
import com.Author.Fitness.User.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.Author.Fitness.Exception.InvalidEmailCodeException;
import com.Author.Fitness.Exception.TooManyAttemptsException;
import com.Author.Fitness.Security.LoginRateLimiter;

import java.time.Duration;

@Service
@RequiredArgsConstructor
public class EmailVerificationService {

    private final ActionTokenService actionTokenService;
    private final UserRepository userRepository;
    private final EmailCodeService emailCodeService;
    private final LoginRateLimiter loginRateLimiter;

    @Transactional
    public void verify(String rawToken) {
        Long userId = actionTokenService.consume(
                rawToken,
                ActionTokenType.EMAIL_VERIFICATION
        );

        UserEntity user = userRepository.findById(userId)
                .orElseThrow(InvalidActionTokenException::new);

        user.setEmailVerified(true);
    }

    @Transactional(noRollbackFor = InvalidEmailCodeException.class)
    public void verifyCode(String email, String code) {
        UserEntity user = userRepository.findByEmailAndEmailVerifiedFalse(email)
                .orElseThrow(InvalidEmailCodeException::new);
        emailCodeService.consume(user, ActionTokenType.EMAIL_VERIFICATION, code);
        user.setEmailVerified(true);
    }

    @Transactional
    public void resend(String email, String clientIp) {
        Duration retryAfter =
                loginRateLimiter.acquireVerificationResendAttempt(email, clientIp);

        if (!retryAfter.isZero()) {
            throw new TooManyAttemptsException(retryAfter);
        }

        userRepository.findByEmailAndEmailVerifiedFalse(email)
                .ifPresent(user -> emailCodeService.issue(user, ActionTokenType.EMAIL_VERIFICATION));
    }
}
