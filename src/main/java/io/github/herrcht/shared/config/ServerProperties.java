package io.github.herrcht.shared.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Configuration
@ConfigurationProperties(prefix = "herrcht.server")
@Getter
@Setter
public class ServerProperties {

    private String name = "Herrcht Server";
    private boolean registrationEnabled = true;
    private String docsDir = "./config/docs";

    private Links links = new Links();
    private RateLimit rateLimit = new RateLimit();
    private AdminActions admin = new AdminActions();
    private AdminShell adminShell = new AdminShell();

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
        private List<String> trustedProxies = List.of(
                "127.0.0.1/32",
                "::1/128",
                "10.0.0.0/8",
                "172.16.0.0/12",
                "192.168.0.0/16"
        );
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
}