package io.github.herrcht.apps.moderation;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface ModerationEnforcementPort {

    Optional<ActiveRestriction> findActiveBan(UUID userId);

    Optional<ActiveRestriction> findActiveChatMute(UUID userId);

    boolean isSanctionOwnedByUser(UUID sanctionId, UUID userId);

    void validateAndAttachAppeal(UUID playerUserId, UUID sanctionId, UUID appealThreadId);

    record ActiveRestriction(
            UUID sanctionId,
            String type,
            String reason,
            Instant expiresAt
    ) {
    }
}