package io.github.herrcht.apps.iam.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ConfirmEmailRequest(
        @NotBlank(message = "Verification code is required.")
        @Size(max = 32)
        String code
) {
}