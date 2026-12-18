package io.github.herrcht.apps.moderation.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RevokeSanctionRequest(
        @NotBlank(message = "Revocation reason is required.")
        @Size(min = 5, max = 500, message = "Revocation reason must be between 5 and 500 characters.")
        String reason
) {}