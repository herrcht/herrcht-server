package io.github.herrcht.apps.shared.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ServerPropertiesTest {

    @Test
    @DisplayName("Should expose expected default server, security, admin shell, and messaging properties")
    void shouldExposeExpectedDefaults() {
        ServerProperties props = new ServerProperties();
        props.sanitize();

        assertEquals("Herrcht Server", props.getName());
        assertTrue(props.isRegistrationEnabled());
        assertEquals("./config/docs", props.getDocsDir());

        assertNotNull(props.getLinks());
        assertNull(props.getLinks().getHomepageUrl());
        assertNull(props.getLinks().getTermsOfServiceUrl());
        assertNull(props.getLinks().getCodeOfConductUrl());

        assertNotNull(props.getRateLimit());
        assertTrue(props.getRateLimit().isEnabled());
        assertEquals("memory", props.getRateLimit().getStore());
        assertEquals(60, props.getRateLimit().getRequestsPerMinute());
        assertFalse(props.getRateLimit().isWarnOnPrivateIp());

        assertNotNull(props.getAdmin());
        assertTrue(props.getAdmin().isUserRenameEnabled());
        assertFalse(props.getAdmin().isUserPasswordResetEnabled());
        assertFalse(props.getAdmin().isUserDeleteEnabled());

        assertNotNull(props.getAdminShell());
        assertTrue(props.getAdminShell().isEnabled());
        assertEquals("127.0.0.1", props.getAdminShell().getBindAddress());
        assertEquals(9090, props.getAdminShell().getPort());
        assertEquals("./.data/admin.token", props.getAdminShell().getTokenFile());

        assertNotNull(props.getMessaging());
        assertEquals(140, props.getMessaging().getMaxSubjectLength());
        assertEquals(4000, props.getMessaging().getMaxBodyLength());

        assertNotNull(props.getMessaging().getChat());
        assertTrue(props.getMessaging().getChat().isEnabled());
        assertEquals(500, props.getMessaging().getChat().getMaxMessageLength());
        assertTrue(props.getMessaging().getChat().isLogMessages());
    }

    @Test
    @DisplayName("Should sanitize out-of-bounds and null messaging/chat properties")
    void shouldSanitizeInvalidMessagingSettings() {
        ServerProperties props = new ServerProperties();
        ServerProperties.Messaging messaging = props.getMessaging();

        messaging.setMaxSubjectLength(5);
        messaging.setMaxBodyLength(10);
        messaging.getChat().setMaxMessageLength(10);
        props.sanitize();

        assertEquals(140, messaging.getMaxSubjectLength());
        assertEquals(4000, messaging.getMaxBodyLength());
        assertEquals(500, messaging.getChat().getMaxMessageLength());

        messaging.setMaxSubjectLength(500);
        messaging.setMaxBodyLength(20000);
        messaging.getChat().setMaxMessageLength(9999);
        props.sanitize();

        assertEquals(140, messaging.getMaxSubjectLength());
        assertEquals(4000, messaging.getMaxBodyLength());
        assertEquals(500, messaging.getChat().getMaxMessageLength());

        messaging.setChat(null);
        props.sanitize();
        assertNotNull(messaging.getChat());

        props.setMessaging(null);
        props.sanitize();
        assertNotNull(props.getMessaging());
    }

    @Test
    @DisplayName("Should restore nested property groups when set to null")
    void shouldRestoreNullNestedPropertyGroups() {
        ServerProperties props = new ServerProperties();
        props.setLinks(null);
        props.setRateLimit(null);
        props.setAdmin(null);
        props.setAdminShell(null);
        props.setMessaging(null);

        props.sanitize();

        assertNotNull(props.getLinks());
        assertNotNull(props.getRateLimit());
        assertNotNull(props.getAdmin());
        assertNotNull(props.getAdminShell());
        assertNotNull(props.getMessaging());
    }
}