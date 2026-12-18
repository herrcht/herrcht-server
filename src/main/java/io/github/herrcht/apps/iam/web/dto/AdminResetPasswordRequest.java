package io.github.herrcht.apps.iam.web.dto;

import io.github.herrcht.apps.shared.validation.ValidPassword;
import jakarta.validation.constraints.NotBlank;

public record AdminResetPasswordRequest(
        @NotBlank(message = "New password is required.")
        @ValidPassword
        String newPassword
) {
}