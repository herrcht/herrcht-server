package io.github.herrcht.mail;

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
    private SmtpProperties smtp = new SmtpProperties();

    /**
     * Mapa arbitrário por providerId para plugins externos.
     * Ex.: herrcht.mail.providers.resend.apiKey=...
     */
    private Map<String, Map<String, String>> providers = new LinkedHashMap<>();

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