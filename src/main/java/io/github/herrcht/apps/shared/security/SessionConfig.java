package io.github.herrcht.apps.shared.security;

import io.github.herrcht.apps.shared.logging.LogContextHelper;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.serializer.JdkSerializationRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializer;
import org.springframework.data.redis.serializer.SerializationException;
import org.springframework.session.Session;
import org.springframework.session.SessionRepository;
import org.springframework.session.data.redis.config.annotation.web.http.EnableRedisIndexedHttpSession;
import org.springframework.session.jdbc.config.annotation.web.http.EnableJdbcHttpSession;
import org.springframework.session.web.http.HeaderHttpSessionIdResolver;
import org.springframework.session.web.http.HttpSessionIdResolver;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

@Slf4j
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

        @Bean
        public RedisSerializer<Object> springSessionDefaultRedisSerializer() {
            return new ResilientJdkRedisSerializer();
        }

        @Bean
        public static BeanPostProcessor sessionRedisTemplateSerializerPostProcessor(
                ObjectProvider<RedisSerializer<Object>> serializerProvider
        ) {
            return new BeanPostProcessor() {
                @Override
                public Object postProcessAfterInitialization(Object bean, String beanName) throws BeansException {
                    if ("sessionRedisTemplate".equals(beanName)
                            && bean instanceof org.springframework.data.redis.core.RedisTemplate<?, ?> template) {
                        RedisSerializer<Object> serializer = serializerProvider.getIfAvailable();
                        if (serializer != null) {
                            @SuppressWarnings("unchecked")
                            var objectTemplate = (org.springframework.data.redis.core.RedisTemplate<Object, Object>) template;
                            objectTemplate.setDefaultSerializer(serializer);
                            objectTemplate.setValueSerializer(serializer);
                            objectTemplate.setHashValueSerializer(serializer);
                        }
                    }
                    return bean;
                }
            };
        }
    }

    static final class ResilientJdkRedisSerializer implements RedisSerializer<Object> {

        private final JdkSerializationRedisSerializer delegate;

        ResilientJdkRedisSerializer() {
            ClassLoader classLoader = Thread.currentThread().getContextClassLoader();
            this.delegate = (classLoader != null)
                    ? new JdkSerializationRedisSerializer(classLoader)
                    : new JdkSerializationRedisSerializer();
        }

        @Override
        public byte[] serialize(Object value) throws SerializationException {
            return delegate.serialize(value);
        }

        @Override
        public Object deserialize(byte[] bytes) throws SerializationException {
            if (bytes == null || bytes.length == 0) {
                return null;
            }
            try {
                return delegate.deserialize(bytes);
            } catch (RuntimeException ex) {
                log.warn("Security warning [SESSION_DESERIALIZE_FAILED]: treating session payload as invalid/expired ({})",
                        ex.getClass().getSimpleName());
                markCurrentRequestInvalid();
                return null;
            }
        }
    }

    static final class ResilientSessionRepository implements SessionRepository<Session> {

        private final SessionRepository<Session> delegate;

        ResilientSessionRepository(SessionRepository<Session> delegate) {
            this.delegate = delegate;
        }

        @Override
        public Session createSession() {
            return delegate.createSession();
        }

        @Override
        public void save(Session session) {
            delegate.save(session);
        }

        @Override
        public Session findById(String id) {
            try {
                return delegate.findById(id);
            } catch (SerializationException | IllegalStateException ex) {
                log.warn("Security warning [SESSION_INVALID_MAPPED]: treating session as invalid/expired ({})",
                        ex.getClass().getSimpleName());
                markCurrentRequestInvalid();
                try {
                    delegate.deleteById(id);
                } catch (RuntimeException ignored) {
                    // Evita mascarar a invalidação caso a chave já tenha expirado/removido
                }
                return null;
            }
        }

        @Override
        public void deleteById(String id) {
            delegate.deleteById(id);
        }
    }

    private static void markCurrentRequestInvalid() {
        RequestAttributes attrs = RequestContextHolder.getRequestAttributes();
        if (attrs instanceof ServletRequestAttributes servletAttrs) {
            HttpServletRequest request = servletAttrs.getRequest();
            LogContextHelper.markSessionInvalid(request);
        }
    }
}