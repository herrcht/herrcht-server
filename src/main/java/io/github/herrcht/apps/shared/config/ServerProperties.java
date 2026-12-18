package io.github.herrcht.apps.shared.config;

import jakarta.annotation.PostConstruct;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.util.Set;

@Slf4j
@Configuration
@ConfigurationProperties(prefix = "herrcht.server")
@Getter
@Setter
public class ServerProperties {

    private static final Set<String> LOOPBACK_ADDRESSES = Set.of("127.0.0.1", "localhost", "::1", "0:0:0:0:0:0:0:1");

    private String name = "Herrcht Server";
    private boolean registrationEnabled = true;
    private String docsDir = "./config/docs";

    private Links links = new Links();
    private RateLimit rateLimit = new RateLimit();
    private AdminActions admin = new AdminActions();
    private AdminShell adminShell = new AdminShell();
    private Messaging messaging = new Messaging();

    @PostConstruct
    public void sanitize() {
        if (links == null) {
            links = new Links();
        }
        if (rateLimit == null) {
            rateLimit = new RateLimit();
        }
        if (admin == null) {
            admin = new AdminActions();
        }
        if (adminShell == null) {
            adminShell = new AdminShell();
        }
        if (messaging == null) {
            messaging = new Messaging();
        }
        messaging.sanitize();

        if (adminShell.isEnabled() && adminShell.getBindAddress() != null
                && !LOOPBACK_ADDRESSES.contains(adminShell.getBindAddress().trim().toLowerCase())) {
            log.warn("Security warning: herrcht.server.admin-shell.bind-address is set to non-loopback address '{}'. Ensure network/firewall isolation.",
                    adminShell.getBindAddress());
        }
    }

    @Getter
    @Setter
    public static class Links {
        private String homepageUrl;
        private String termsOfServiceUrl;
        private String codeOfConductUrl;
    }

    @Getter
    @Setter
    public static class RateLimit {
        private boolean enabled = true;
        private String store = "memory"; // memory, jdbc ou redis
        private int requestsPerMinute = 60;
        private boolean warnOnPrivateIp = false;
    }

    @Getter
    @Setter
    public static class AdminActions {
        private boolean userRenameEnabled = true;
        private boolean userPasswordResetEnabled = false;
        private boolean userDeleteEnabled = false;
    }

    @Getter
    @Setter
    public static class AdminShell {
        private boolean enabled = true;
        private String bindAddress = "127.0.0.1";
        private int port = 9090;
        private String tokenFile = "./.data/admin.token";
    }

    @Getter
    @Setter
    public static class Messaging {
        private int maxSubjectLength = 140;
        private int maxBodyLength = 4000;
        private Chat chat = new Chat();

        public void sanitize() {
            if (maxSubjectLength < 20 || maxSubjectLength > 140) {
                log.warn("Invalid herrcht.server.messaging.max-subject-length ({}). Falling back to 140.", maxSubjectLength);
                maxSubjectLength = 140;
            }
            if (maxBodyLength < 100 || maxBodyLength > 4000) {
                log.warn("Invalid herrcht.server.messaging.max-body-length ({}). Falling back to 4000.", maxBodyLength);
                maxBodyLength = 4000;
            }
            if (chat == null) {
                chat = new Chat();
            }
            chat.sanitize();
        }
    }

    @Getter
    @Setter
    public static class Chat {
        private boolean enabled = true;
        private int maxMessageLength = 500;
        private boolean logMessages = true;

        public void sanitize() {
            if (maxMessageLength < 50 || maxMessageLength > 2000) {
                log.warn("Invalid herrcht.server.messaging.chat.max-message-length ({}). Falling back to 500.", maxMessageLength);
                maxMessageLength = 500;
            }
        }
    }
}