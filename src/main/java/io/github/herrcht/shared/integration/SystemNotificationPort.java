package io.github.herrcht.shared.integration;

import java.util.UUID;

public interface SystemNotificationPort {

    UUID sendSystemNotification(
            UUID targetUserId,
            String subject,
            String body,
            String referenceType,
            UUID referenceId
    );

    int broadcastSystemNotification(
            UUID actorUserId,
            String targetRoleCode, // null ou blank => todos os usuários não-staff
            String subject,
            String body
    );
}