package io.github.herrcht.messaging.web.dto;

import io.github.herrcht.shared.validation.ValidMessageLength;
import jakarta.validation.constraints.NotBlank;

public record ReplyThreadRequest(
        @NotBlank(message = "Reply body is required.")
        @ValidMessageLength(type = ValidMessageLength.FieldType.BODY)
        String body
) {}