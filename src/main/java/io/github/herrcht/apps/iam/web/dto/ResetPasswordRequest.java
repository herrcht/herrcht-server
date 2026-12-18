package io.github.herrcht.apps.iam.web.dto;

import io.github.herrcht.apps.shared.validation.ValidPassword;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ResetPasswordRequest(
        @NotBlank(message = "Email is required.")
        @Email(message = "Invalid email format.")
        @Size(max = 255)
        String email,

        @NotBlank(message = "Recovery code is required.")
        @Size(max = 32)
        String code,

        @NotBlank(message = "New password is required.")
        @ValidPassword
        String newPassword
) {
}