package com.Author.Fitness.User;

import com.Author.Fitness.Auth.ActionTokenRepository;
import com.Author.Fitness.Auth.RefreshTokenService;
import com.Author.Fitness.Auth.dto.ActionTokenType;
import com.Author.Fitness.Auth.dto.AuthResponse;
import com.Author.Fitness.Exception.InvalidCurrentPasswordException;
import com.Author.Fitness.Exception.TooManyAttemptsException;
import com.Author.Fitness.Security.CustomUserDetails;
import com.Author.Fitness.Security.JwtService;
import com.Author.Fitness.Security.LoginRateLimiter;
import com.Author.Fitness.User.dto.ChangePasswordRequest;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityNotFoundException;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.access.AccessDeniedException;

import java.time.Duration;
import java.time.Instant;


@Service
@RequiredArgsConstructor
@Slf4j
public class PasswordService {

    private final LoginRateLimiter loginRateLimiter;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final RefreshTokenService refreshTokenService;
    private final JwtService jwtService;
    private final EntityManager entityManager;
    private final ActionTokenRepository actionTokens;


    @Transactional
    public AuthResponse changePassword(
            Long currentUserId,
            ChangePasswordRequest request,
            String clientIp
    ){
        Duration retryAfter = acquirePasswordChangeAttempt(currentUserId, clientIp);
        if (!retryAfter.isZero()) {
            throw new TooManyAttemptsException(retryAfter);
        }

        UserEntity user = userRepository.findById(currentUserId)
                .orElseThrow(() -> new EntityNotFoundException("User not found"));
        entityManager.refresh(user, LockModeType.PESSIMISTIC_WRITE);

        if (user.isDemo()) {
            throw new AccessDeniedException(
                    "Demo users cannot change passwords"
            );
        }

        if (!passwordEncoder.matches(request.currentPassword(), user.getPassword())){
            throw new InvalidCurrentPasswordException();
        }


        user.changePasswordHash(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);
        recordPasswordChangeSuccess(currentUserId, clientIp);

        actionTokens.invalidateUnused(currentUserId, ActionTokenType.PASSWORD_RESET, Instant.now());
        refreshTokenService.revokeAllForUser(currentUserId);

        CustomUserDetails userDetails = new CustomUserDetails(user);
        String accessToken = jwtService.generateToken(userDetails);
        String refreshToken = refreshTokenService.create(user);

        return new AuthResponse(accessToken, refreshToken);
    }

    private Duration acquirePasswordChangeAttempt(Long userId, String clientIp) {
        try {
            return loginRateLimiter.acquirePasswordChangeAttempt(userId, clientIp);
        } catch (DataAccessException e) {
            log.error("Redis unavailable; password-change rate limiting is bypassed", e);
            return Duration.ZERO;
        }
    }


    private void recordPasswordChangeSuccess(Long userId, String clientIp) {
        try {
            loginRateLimiter.recordPasswordChangeSuccess(userId, clientIp);
        } catch (DataAccessException e) {
            log.error("Redis unavailable; password-change counter was not cleared", e);
        }
    }

}