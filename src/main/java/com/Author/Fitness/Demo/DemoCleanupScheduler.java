package com.Author.Fitness.Demo;

import com.Author.Fitness.User.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Slf4j
@Component
@RequiredArgsConstructor
public class DemoCleanupScheduler {

    private final UserRepository userRepository;

    @Scheduled(fixedDelayString = "${app.demo.cleanup-interval:PT1H}")
    public void cleanupExpiredUsers() {

        int deleted = userRepository.deleteExpiredDemoUsers(Instant.now());

        log.info("Deleted {} expired demo accounts", deleted);
    }
}