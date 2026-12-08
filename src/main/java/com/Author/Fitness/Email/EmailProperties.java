package com.Author.Fitness.Email;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

@Getter
@Setter
@Component
@Validated
@ConfigurationProperties(prefix = "app.mail")
public class EmailProperties {

    @NotBlank
    @Email
    private String from;

    @NotBlank
    private String frontendBaseUrl;
}