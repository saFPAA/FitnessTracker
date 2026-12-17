package com.Author.Fitness.Auth;

import com.Author.Fitness.Demo.DemoCleanupScheduler;
import com.Author.Fitness.Security.JwtService;
import com.Author.Fitness.Support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@TestPropertySource(properties = {
        "app.demo.enabled=true",
        "security.login-rate-limit.max-demo-attempts-per-ip=2"
})
class DemoAuthIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    JwtService jwt;

    @Autowired
    DemoCleanupScheduler cleanup;

    private Tokens demo() throws Exception {
        return tokensFrom(mockMvc.perform(post("/api/auth/demo"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty()));
    }

    private int count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Integer.class, args);
    }

    // Вход без почты и кода подтверждения
    @Test
    void opensDiaryWithoutEmailOrCode() throws Exception {
        Tokens guest = demo();

        long id = jwt.extractUserId(guest.access());

        var claims = jwt.extractClaim(guest.access(), c -> c);

        assertThat(claims)
                .containsEntry("demo", true)
                .containsEntry("role", "USER");

        assertThat(count("SELECT count(*) FROM email_codes")).isZero();
        assertThat(count("SELECT count(*) FROM email_outbox")).isZero();

        mockMvc.perform(get("/api/workout/user/{id}", id)
                        .header("Authorization", bearer(guest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(13));

        assertThat(count("""
                SELECT count(*) FROM workouts w
                JOIN workout_exercises x ON x.workout_id = w.id
                JOIN workout_sets s ON s.workout_exercise_id = x.id
                WHERE w.user_id = ?
                """, id)).isEqualTo(99);
    }

    // Наличие YouTube-ссылок у всех демоупражнений
    @Test
    void demoExercisesHaveYouTubeVideos() throws Exception {
        Tokens guest = demo();

        var ids = jdbc.queryForList("""
                SELECT DISTINCT x.exercise_id
                FROM workout_exercises x
                JOIN workouts w ON w.id = x.workout_id
                WHERE w.user_id = ?
                """, Long.class, jwt.extractUserId(guest.access()));

        assertThat(ids).hasSize(6);

        for (long id : ids) {
            mockMvc.perform(get("/api/exercise/{id}", id)
                            .header("Authorization", bearer(guest)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.videoUrl", matchesPattern(
                            "https://www[.]youtube[.]com/watch[?]v=[A-Za-z0-9_-]{11}"
                    )));
        }
    }

    // Два гостя не имеют доступа к тренировкам друг друга
    @Test
    void guestsHaveSeparateDiaries() throws Exception {
        Tokens first = demo();
        Tokens second = demo();

        long id = jwt.extractUserId(first.access());

        assertThat(jwt.extractUserId(second.access()))
                .isNotEqualTo(id);

        long workout = createWorkout(first.access(), id, "Demo");

        mockMvc.perform(get("/api/workout/{id}", workout)
                        .header("Authorization", bearer(second)))
                .andExpect(status().isForbidden());
    }

    // Запрет смены и восстановления пароля
    @Test
    void guestCannotChangeOrRecoverPassword() throws Exception {
        Tokens guest = demo();

        mockMvc.perform(patch("/api/user/me/password")
                        .header("Authorization", bearer(guest))
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {
                                    "currentPassword":"password123",
                                    "newPassword":"newPassword123"
                                }
                                """))
                .andExpect(status().isForbidden());

        String email = jdbc.queryForObject(
                "SELECT email FROM users WHERE id = ?",
                String.class,
                jwt.extractUserId(guest.access())
        );

        mockMvc.perform(post("/api/auth/forgot-password")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"email":"%s"}
                                """.formatted(email)))
                .andExpect(status().isAccepted());

        assertThat(count("SELECT count(*) FROM email_codes")).isZero();
        assertThat(count("SELECT count(*) FROM email_outbox")).isZero();
    }

    // Сохранение деморежима при обновлении JWT
    @Test
    void refreshKeepsGuestIdentity() throws Exception {
        Tokens guest = demo();

        Tokens next = refresh(guest.refresh());

        assertThat(jwt.extractUserId(next.access()))
                .isEqualTo(jwt.extractUserId(guest.access()));

        var claims = jwt.extractClaim(next.access(), c -> c);

        assertThat(claims).containsEntry("demo", true);

        assertThat(next.refresh()).isNotEqualTo(guest.refresh());
    }

    // Искусственно завершаем срок жизни аккаунта
    private void expire(long id) {
        jdbc.update("""
                UPDATE users
                SET demo_expires_at = now() - interval '1 minute'
                WHERE id = ?
                """, id);
    }

    // Проверяем блокировку ещё до физического удаления аккаунта
    @Test
    void expiredGuestLosesAccessBeforeCleanup() throws Exception {
        Tokens guest = demo();

        long id = jwt.extractUserId(guest.access());

        expire(id);

        mockMvc.perform(get("/api/workout/user/{id}", id)
                        .header("Authorization", bearer(guest)))
                .andExpect(status().isUnauthorized());

        refreshRaw(guest.refresh())
                .andExpect(status().isUnauthorized());

        assertThat(count(
                "SELECT count(*) FROM users WHERE id = ?", id
        )).isOne();
    }

    // Очистка удаляет только просроченные демоаккаунты
    @Test
    void cleanupDeletesOnlyExpiredGuests() throws Exception {
        long expired = jwt.extractUserId(demo().access());
        long active = jwt.extractUserId(demo().access());

        registerVerified("Regular");

        long regular = userId("Regular");

        expire(expired);

        cleanup.cleanupExpiredUsers();

        assertThat(count(
                "SELECT count(*) FROM users WHERE id = ?", expired
        )).isZero();

        assertThat(count(
                "SELECT count(*) FROM workouts WHERE user_id = ?", expired
        )).isZero();

        assertThat(count(
                "SELECT count(*) FROM refresh_tokens WHERE user_id = ?", expired
        )).isZero();

        assertThat(count(
                "SELECT count(*) FROM users WHERE id IN (?, ?)",
                active, regular
        )).isEqualTo(2);
    }

    // Ограничение количества демовходов с одного IP
    @Test
    void limitsDemoPerIp() throws Exception {
        demo();
        demo();

        mockMvc.perform(post("/api/auth/demo"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string(
                        "Retry-After",
                        matchesPattern("[1-9][0-9]*")
                ));

        assertThat(count("SELECT count(*) FROM users"))
                .isEqualTo(2);

        mockMvc.perform(post("/api/auth/demo").with(request -> {
            request.setRemoteAddr("192.0.2.10");
            return request;
        })).andExpect(status().isOk());
    }
}

@TestPropertySource(properties = "app.demo.enabled=false")
class DemoDisabledIntegrationTest extends AbstractIntegrationTest {

    @Test
    void disabledDemoCreatesNoAccount() throws Exception {
        mockMvc.perform(post("/api/auth/demo"))
                .andExpect(status().isForbidden());

        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM users",
                Integer.class
        )).isZero();
    }
}