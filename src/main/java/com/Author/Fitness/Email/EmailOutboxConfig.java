package com.Author.Fitness.Email;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.encrypt.Encryptors;
import org.springframework.security.crypto.encrypt.TextEncryptor;

@Configuration
public class EmailOutboxConfig {

    @Bean
    public TextEncryptor outboxEncryptor(
            @Value("${app.mail.outbox.secret}") String secret,
            @Value("${app.mail.outbox.salt}") String salt
    ) {
        return Encryptors.delux(secret, salt);
    }
}