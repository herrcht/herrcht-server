package io.github.herrcht.moderation;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface ModerationEnforcementPort {

    Optional<ActiveRestriction> findActiveBan(UUID userId);

    Optional<ActiveRestriction> findActiveChatMute(UUID userId);

    record ActiveRestriction(
            UUID sanctionId,
            String type,
            String reason,
            Instant expiresAt
    ) {
    }
}