package io.github.herrcht.apps.shared.security;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.session.data.redis.config.annotation.web.http.EnableRedisIndexedHttpSession;
import org.springframework.session.jdbc.config.annotation.web.http.EnableJdbcHttpSession;
import org.springframework.session.web.http.HeaderHttpSessionIdResolver;
import org.springframework.session.web.http.HttpSessionIdResolver;

@Configuration
public class SessionConfig {

    @Bean
    public HttpSessionIdResolver httpSessionIdResolver() {
        return HeaderHttpSessionIdResolver.xAuthToken();
    }

    @Configuration
    @ConditionalOnProperty(name = "herrcht.session.store", havingValue = "jdbc", matchIfMissing = true)
    @EnableJdbcHttpSession(maxInactiveIntervalInSeconds = 2592000) // 30 dias
    static class JdbcSessionConfig {
    }

    @Configuration
    @ConditionalOnProperty(name = "herrcht.session.store", havingValue = "redis")
    @EnableRedisIndexedHttpSession(maxInactiveIntervalInSeconds = 2592000) // 30 dias
    static class RedisSessionConfig {
    }
}