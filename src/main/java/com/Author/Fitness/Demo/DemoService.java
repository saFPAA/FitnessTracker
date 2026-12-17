package com.Author.Fitness.Demo;

import com.Author.Fitness.Exception.TooManyAttemptsException;
import com.Author.Fitness.Security.LoginRateLimiter;
import com.Author.Fitness.User.Role;
import com.Author.Fitness.User.UserEntity;
import com.Author.Fitness.User.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class DemoService {

    private final DemoProperties properties;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final DemoDataService demoDataService;
    private final LoginRateLimiter rateLimiter;

    public UserEntity createDemoUser(String clientIp) {

        if (!properties.isEnabled()) {
            throw new AccessDeniedException("Demo mode is disabled");
        }

        Duration retryAfter = rateLimiter.acquireDemoAttempt(clientIp);

        if (!retryAfter.isZero()) {
            throw new TooManyAttemptsException(retryAfter);
        }

        String id = UUID.randomUUID().toString().replace("-", "");

        Instant expiresAt = Instant.now()
                .plus(properties.getTtlHours(), ChronoUnit.HOURS);

        UserEntity user = UserEntity.builder()
                .username("demo_" + id.substring(0, 16))
                .email("demo-" + id + "@example.invalid")
                .password(passwordEncoder.encode(UUID.randomUUID().toString()))
                .role(Role.USER)
                .emailVerified(true)
                .demo(true)
                .demoExpiresAt(expiresAt)
                .build();

        UserEntity saved = userRepository.save(user);

        demoDataService.populate(saved.getId(), LocalDate.now());

        return saved;
    }
}