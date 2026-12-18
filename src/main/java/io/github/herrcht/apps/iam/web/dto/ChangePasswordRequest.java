package io.github.herrcht.apps.iam.web.dto;

import io.github.herrcht.apps.shared.validation.ValidPassword;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChangePasswordRequest(
        @NotBlank(message = "Current password is required.")
        String currentPassword,

        @NotBlank(message = "New password is required.")
        @ValidPassword
        String newPassword,

        @Size(max = 32)
        String verificationCode
) {
}