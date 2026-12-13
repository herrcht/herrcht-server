package io.github.herrcht.moderation;

import java.util.UUID;

public interface AccountSessionRevoker {

    void revokeAllSessionsForUser(UUID userId);
}