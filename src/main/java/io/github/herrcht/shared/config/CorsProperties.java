package io.github.herrcht.shared.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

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
}