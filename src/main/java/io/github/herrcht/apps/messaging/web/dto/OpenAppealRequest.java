package io.github.herrcht.apps.messaging.web.dto;

import io.github.herrcht.apps.shared.validation.ValidMessageLength;
import jakarta.validation.constraints.NotBlank;

import java.util.UUID;

public record OpenAppealRequest(
        UUID sanctionId,

        @NotBlank(message = "Subject is required.")
        @ValidMessageLength(type = ValidMessageLength.FieldType.SUBJECT)
        String subject,

        @NotBlank(message = "Body is required.")
        @ValidMessageLength(type = ValidMessageLength.FieldType.BODY)
        String body
) {}