package com.Author.Fitness.Email;

import com.Author.Fitness.Auth.EmailCodeService;
import lombok.RequiredArgsConstructor;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.web.util.UriComponentsBuilder;

@Service
@RequiredArgsConstructor
public class EmailService {

    private final JavaMailSender mailSender;
    private final EmailProperties properties;

    public void sendCode(String recipient, String subject, String code) {
        String text = """
                %s в Fitness Tracker

                Ваш код: %s

                Код действует %d минут. Никому его не сообщайте.
                Если вы не запрашивали код, проигнорируйте это письмо.
                """.formatted(subject, code, EmailCodeService.LIFETIME.toMinutes());
        send(recipient, subject + " — Fitness Tracker", text);
    }

    public void sendVerificationEmail(String recipient, String rawToken) {
        String link = buildLink("/verify-email", rawToken);

        String text = """
                Вы зарегистрировались в Fitness Tracker

                Для подтверждения почты перейдите по ссылке:
                %s

                Если вы не регистрировались, проигнорируйте это письмо.
                """.formatted(link);

        send(recipient, "Подтверждение почты - Fitness Tracker", text);
    }

    public void sendPasswordResetEmail(String recipient, String rawToken) {
        String link = buildLink("/reset-password", rawToken);

        String text = """
                Получен запрос на сброс пароля Fitness Tracker.

                Чтобы установить новый пароль, перейдите по ссылке:
                %s

                Если вы не запрашивали сброс, проигнорируйте это письмо.
                Ваш пароль не изменится.
                """.formatted(link);

        send(recipient, "Сброс пароля - Fitness Tracker", text);
    }

    private String buildLink(String path, String rawToken) {
        return UriComponentsBuilder
                .fromUriString(properties.getFrontendBaseUrl())
                .path(path)
                .queryParam("token", rawToken)
                .build()
                .encode()
                .toUriString();
    }

    private void send(String recipient, String subject, String text) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(properties.getFrom());
        message.setTo(recipient);
        message.setSubject(subject);
        message.setText(text);

        mailSender.send(message);
    }
}
