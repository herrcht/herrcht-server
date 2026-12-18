package io.github.herrcht.apps.mail;

import io.github.herrcht.apps.mail.internal.MailPluginRegistry;
import io.github.herrcht.mail.sdks.mail.MailDeliveryException;
import io.github.herrcht.mail.sdks.mail.OutboundEmail;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class MailPluginRegistryTest {

    @TempDir
    Path tempPluginsDir;

    @Test
    void defaultsToNoopProviderWhenNoneConfigured() throws Exception {
        MailModuleProperties mailProps = new MailModuleProperties();
        mailProps.setProvider("none");

        PluginRuntimeProperties pluginProps = new PluginRuntimeProperties();
        pluginProps.setDir(tempPluginsDir.toString());

        MailPluginRegistry registry = new MailPluginRegistry(mailProps, pluginProps);
        registry.initialize();

        assertFalse(registry.isMailEnabled());
        assertEquals("noop", registry.activeProviderId());
        assertTrue(registry.checkHealth().healthy());

        OutboundEmail email = OutboundEmail.builder()
                .to("player@example.com")
                .subject("Test")
                .textBody("Body")
                .build();

        MailDeliveryException ex = assertThrows(MailDeliveryException.class, () -> registry.deliver(email));
        assertFalse(ex.isTransient());
        registry.shutdown();
    }

    @Test
    void failsFastWhenUnknownProviderConfigured() {
        MailModuleProperties mailProps = new MailModuleProperties();
        mailProps.setProvider("non-existent-provider");

        PluginRuntimeProperties pluginProps = new PluginRuntimeProperties();
        pluginProps.setDir(tempPluginsDir.toString());

        MailPluginRegistry registry = new MailPluginRegistry(mailProps, pluginProps);
        assertThrows(IllegalStateException.class, registry::initialize);
    }

    @Test
    void initializesSmtpProviderWithValidProperties() throws Exception {
        MailModuleProperties mailProps = new MailModuleProperties();
        mailProps.setProvider("smtp");
        mailProps.setFromAddress("noreply@herrcht.example.com");
        mailProps.getSmtp().setHost("smtp.example.com");
        mailProps.getSmtp().setPort(587);

        PluginRuntimeProperties pluginProps = new PluginRuntimeProperties();
        pluginProps.setDir(tempPluginsDir.toString());

        MailPluginRegistry registry = new MailPluginRegistry(mailProps, pluginProps);
        registry.initialize();

        assertTrue(registry.isMailEnabled());
        assertEquals("smtp", registry.activeProviderId());
        registry.shutdown();
    }
}