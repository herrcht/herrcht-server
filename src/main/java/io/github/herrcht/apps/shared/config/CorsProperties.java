package io.github.herrcht.apps.shared.config;

import jakarta.annotation.PostConstruct;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Slf4j
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "herrcht.cors")
public class CorsProperties {

    /**
     * Lista explícita de origens permitidas para requisições via navegador (CORS).
     * Nunca utilize "*" em produção.
     */
    private List<String> allowedOrigins = new ArrayList<>();

    @PostConstruct
    public void validate() {
        if (allowedOrigins != null && allowedOrigins.stream().anyMatch(o -> "*".equals(o != null ? o.trim() : null))) {
            log.warn("Security warning: herrcht.cors.allowed-origins contains wildcard '*'. Restrict this to explicit origins in production.");
        }
    }
}