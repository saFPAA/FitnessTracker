package com.Author.Fitness.Email;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

@Configuration
@EnableScheduling
@RequiredArgsConstructor
@ConditionalOnProperty(
        name = "app.mail.outbox.worker-enabled",
        havingValue = "true"
)
public class EmailOutboxScheduler {

    private final EmailOutboxProcessor processor;

    @Scheduled(fixedDelay = 5_000)
    public void sendPendingEmails() {
        for (int i = 0; i < 10; i++) {
            if (!processor.processNext()) {
                break;
            }
        }
    }
}