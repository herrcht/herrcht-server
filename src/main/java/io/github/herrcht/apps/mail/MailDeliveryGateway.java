package io.github.herrcht.apps.mail;

import io.github.herrcht.mail.sdks.mail.MailDeliveryException;
import io.github.herrcht.mail.sdks.mail.MailDeliveryResult;
import io.github.herrcht.mail.sdks.mail.MailProviderHealth;
import io.github.herrcht.mail.sdks.mail.OutboundEmail;

/**
 * Fachada pública do módulo de e-mail para o restante do Herrcht Server.
 */
public interface MailDeliveryGateway {

    /**
     * Indica se há um provedor real de e-mail ativo (ex.: {@code smtp} ou plugin externo).
     * Retorna {@code false} quando o provedor ativo é {@code noop}.
     */
    boolean isMailEnabled();

    /**
     * Retorna o identificador do provedor atualmente ativo.
     */
    String activeProviderId();

    /**
     * Consulta o estado de saúde do provedor ativo.
     */
    MailProviderHealth checkHealth();

    /**
     * Entrega o e-mail através do provedor ativo até o agente/MTA responsável.
     */
    MailDeliveryResult deliver(OutboundEmail email) throws MailDeliveryException;
}