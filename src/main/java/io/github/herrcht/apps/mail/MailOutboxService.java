package io.github.herrcht.apps.mail;

import java.util.UUID;

/**
 * Porta pública do módulo {@code mail} para agendamento transacional de e-mails.
 */
public interface MailOutboxService {

    /**
     * Renderiza o template no idioma adequado e persiste a mensagem na tabela {@code outbound_emails}
     * dentro da transação atual. Se {@code idempotencyKey} já existir, retorna o ID já enfileirado.
     */
    UUID enqueue(EnqueueEmailCommand command);
}