package io.github.herrcht.apps.messaging.web.dto;

import io.github.herrcht.apps.shared.validation.ValidMessageLength;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record SystemBroadcastRequest(
        @Size(max = 50, message = "Target role code must not exceed 50 characters.")
        @Pattern(
                regexp = "^[A-Za-z0-9_]*$",
                message = "Target role code must contain only letters, numbers, and underscores."
        )
        String targetRoleCode,

        @NotBlank(message = "Broadcast subject is required.")
        @ValidMessageLength(type = ValidMessageLength.FieldType.SUBJECT)
        String subject,

        @NotBlank(message = "Broadcast body is required.")
        @ValidMessageLength(type = ValidMessageLength.FieldType.BODY)
        String body
) {}