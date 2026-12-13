package io.github.herrcht.shared.integration;

import java.util.UUID;

public record SystemNotificationRequestedEvent(
        UUID targetUserId,
        String subject,
        String body,
        String referenceType,
        UUID referenceId
) {
}