package com.Author.Fitness.Auth;

import com.Author.Fitness.Support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;

import static com.Author.Fitness.Auth.dto.ActionTokenType.EMAIL_VERIFICATION;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class EmailCodeTest extends AbstractIntegrationTest {
    @Test
    void verificationCodeIsSingleUseAndBoundToItsPurpose() throws Exception {
        register("test");
        String code = queuedCode("test", EMAIL_VERIFICATION);
        assertThat(code).matches("[0-9]{6}");
        submitCode("verify-reset-code", "test", code).andExpect(status().isBadRequest());
        submitCode("verify-email-code", "unknown", code).andExpect(status().isBadRequest());
        submitCode("verify-email-code", "test", code).andExpect(status().isNoContent());
        submitCode("verify-email-code", "test", code).andExpect(status().isBadRequest());
        login("test", "password123");
    }

    @Test
    void fiveWrongGuessesBlockCodeAndResendRestoresAccess() throws Exception {
        register("test");
        String code = queuedCode("test", EMAIL_VERIFICATION);
        String wrong = code.equals("000000") ? "000001" : "000000";
        for (int attempt = 0; attempt < 5; attempt++) {
            submitCode("verify-email-code", "test", wrong).andExpect(status().isBadRequest());
        }
        submitCode("verify-email-code", "test", code).andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/auth/resend-verification").contentType(APPLICATION_JSON)
                        .content("{\"email\":\"test@example.com\"}"))
                .andExpect(status().isAccepted());
        verifyEmail("test");
    }

    @Test
    void expiredCodeIsRejected() throws Exception {
        register("test");
        String code = queuedCode("test", EMAIL_VERIFICATION);
        jdbc.update("UPDATE email_codes SET expires_at = now() - interval '1 minute'");
        submitCode("verify-email-code", "test", code).andExpect(status().isBadRequest());
    }
}
