package io.github.herrcht.apps.mail;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.LinkedHashMap;
import java.util.Map;

@Getter
@Setter
@ConfigurationProperties(prefix = "herrcht.mail")
public class MailModuleProperties {

    private String provider = "none";
    private String fromAddress;
    private String fromName = "Herrcht";
    private String replyTo;
    private TemplatesProperties templates = new TemplatesProperties();
    private SmtpProperties smtp = new SmtpProperties();
    private Map<String, Map<String, String>> providers = new LinkedHashMap<>();
    private OutboxProperties outbox = new OutboxProperties();

    @Getter
    @Setter
    public static class OutboxProperties {
        private boolean enabled = true;
        private long pollIntervalMs = 5000L;
        private int batchSize = 20;
        private int maxAttempts = 5;
        private long initialBackoffSeconds = 15L;
        private long maxBackoffSeconds = 900L;
        private long staleProcessingSeconds = 300L;
    }

    @Getter
    @Setter
    public static class TemplatesProperties {
        private String dir = "./templates";
        private String defaultLanguage = "en";
    }

    @Getter
    @Setter
    public static class SmtpProperties {
        private String host;
        private int port = 587;
        private String username;
        private String password;
        private boolean auth = true;
        private boolean starttls = true;
        private boolean ssl = false;
        private int connectionTimeoutMs = 5000;
        private int timeoutMs = 10000;
    }
}