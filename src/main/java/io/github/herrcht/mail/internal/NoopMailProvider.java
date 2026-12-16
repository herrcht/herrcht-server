package io.github.herrcht.mail.internal;

import io.github.herrcht.mail.sdk.MailDeliveryException;
import io.github.herrcht.mail.sdk.MailDeliveryResult;
import io.github.herrcht.mail.sdk.MailProvider;
import io.github.herrcht.mail.sdk.MailProviderConfig;
import io.github.herrcht.mail.sdk.MailProviderHealth;
import io.github.herrcht.mail.sdk.OutboundEmail;

public class NoopMailProvider implements MailProvider {

    public static final String ID = "noop";

    @Override
    public String providerId() {
        return ID;
    }

    @Override
    public void initialize(MailProviderConfig config) {
        // Nenhuma configuração necessária
    }

    @Override
    public boolean isEnabled() {
        return false;
    }

    @Override
    public MailProviderHealth healthCheck() {
        return MailProviderHealth.healthy(ID, "Email delivery is disabled (noop provider)");
    }

    @Override
    public MailDeliveryResult send(OutboundEmail email) throws MailDeliveryException {
        throw MailDeliveryException.permanent(
                "Email delivery is disabled on this instance (HERRCHT_MAIL_PROVIDER=none)"
        );
    }
}