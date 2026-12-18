package io.github.herrcht.apps.shared.config;

import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Slf4j
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "herrcht.security.account-tokens")
public class AccountTokensProperties {
    private int verificationCodeTtlMinutes = 15;
    private int verificationResendCooldownSeconds = 60;
    private int passwordCodeTtlMinutes = 15;
    private int passwordResendCooldownSeconds = 60;
    private int revertTokenTtlHours = 168; // 7 dias
    private int maxCodeAttempts = 5;
    private String publicBaseUrl = "http://localhost:8080";
}
