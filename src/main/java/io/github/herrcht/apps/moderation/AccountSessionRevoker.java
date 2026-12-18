package io.github.herrcht.apps.moderation;

import java.util.UUID;

public interface AccountSessionRevoker {

    void revokeAllSessionsForUser(UUID userId);
}