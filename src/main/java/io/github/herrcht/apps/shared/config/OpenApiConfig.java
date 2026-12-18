package io.github.herrcht.apps.shared.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.utils.SpringDocUtils;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.core.annotation.AuthenticationPrincipal;

@Configuration
public class OpenApiConfig {

    public static final String AUTH_TOKEN_SCHEME = "X-Auth-Token";

    static {
        // Evita que parâmetros @AuthenticationPrincipal apareçam na documentação como parâmetros HTTP
        SpringDocUtils.getConfig().addAnnotationsToIgnore(AuthenticationPrincipal.class);
    }

    @Bean
    public OpenAPI herrchtOpenAPI(ServerProperties serverProperties) {
        return new OpenAPI()
                .info(new Info()
                        .title(serverProperties.getName() + " API")
                        .version("v1")
                        .description("REST API specification for " + serverProperties.getName()))
                .addSecurityItem(new SecurityRequirement().addList(AUTH_TOKEN_SCHEME))
                .components(new Components()
                        .addSecuritySchemes(
                                AUTH_TOKEN_SCHEME,
                                new SecurityScheme()
                                        .name("X-Auth-Token")
                                        .type(SecurityScheme.Type.APIKEY)
                                        .in(SecurityScheme.In.HEADER)
                                        .description("Session token returned in the X-Auth-Token response header on POST /api/auth/login")
                        ));
    }
}