package io.github.herrcht.apps.messaging.web.dto;

import io.github.herrcht.apps.shared.validation.ValidMessageLength;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateDirectThreadRequest(
        @NotBlank(message = "Recipient nickname is required.")
        @Size(max = 50, message = "Recipient nickname must not exceed 50 characters.")
        String recipientNickname,

        @NotBlank(message = "Subject is required.")
        @ValidMessageLength(type = ValidMessageLength.FieldType.SUBJECT)
        String subject,

        @NotBlank(message = "Body is required.")
        @ValidMessageLength(type = ValidMessageLength.FieldType.BODY)
        String body
) {}