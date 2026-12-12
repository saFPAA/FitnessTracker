package com.Author.Fitness.Auth.dto;

import com.Author.Fitness.Exception.Validation.MaxUtf8Bytes;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ResetPasswordRequest(
        @NotBlank @Size(max = 43) String token,

        @NotBlank
        @Size(min = 8, message = "Password must be at least 8 characters")
        @MaxUtf8Bytes(value = 72, message = "Password must be no longer than 72 UTF-8 bytes")
        String newPassword
) {}