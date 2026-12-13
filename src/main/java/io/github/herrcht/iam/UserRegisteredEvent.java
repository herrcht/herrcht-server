package io.github.herrcht.iam;

import java.time.Instant;
import java.util.UUID;

public record UserRegisteredEvent(
        UUID userId,
        String nickname,
        String email,
        Instant registeredAt
) {
}