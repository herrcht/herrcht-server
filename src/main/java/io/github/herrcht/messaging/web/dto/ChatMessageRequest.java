package io.github.herrcht.messaging.web.dto;

import io.github.herrcht.shared.validation.ValidMessageLength;
import jakarta.validation.constraints.NotBlank;

public record ChatMessageRequest(
        @NotBlank(message = "Chat message content is required.")
        @ValidMessageLength(type = ValidMessageLength.FieldType.CHAT_MESSAGE)
        String content
) {}