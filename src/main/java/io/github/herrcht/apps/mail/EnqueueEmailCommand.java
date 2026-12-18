package io.github.herrcht.apps.mail;

import java.util.Map;

/**
 * Comando público para enfileirar um e-mail transacional no Outbox persistido.
 */
public record EnqueueEmailCommand(
        String recipientEmail,
        String replyTo,
        String templateKey,
        String preferredLanguage,
        String category,
        String idempotencyKey,
        Map<String, Object> variables
) {
    public static EnqueueEmailCommand of(
            String recipientEmail,
            String templateKey,
            String preferredLanguage,
            String category,
            String idempotencyKey,
            Map<String, Object> variables
    ) {
        return new EnqueueEmailCommand(
                recipientEmail,
                null,
                templateKey,
                preferredLanguage,
                category,
                idempotencyKey,
                variables
        );
    }
}