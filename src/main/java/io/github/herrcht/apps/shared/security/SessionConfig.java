package io.github.herrcht.apps.shared.security;

import lombok.extern.slf4j.Slf4j;
import org.aopalliance.intercept.MethodInterceptor;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.serializer.JdkSerializationRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializer;
import org.springframework.data.redis.serializer.SerializationException;
import org.springframework.session.data.redis.RedisIndexedSessionRepository;
import org.springframework.session.data.redis.config.annotation.web.http.EnableRedisIndexedHttpSession;
import org.springframework.session.jdbc.config.annotation.web.http.EnableJdbcHttpSession;
import org.springframework.session.web.http.HeaderHttpSessionIdResolver;
import org.springframework.session.web.http.HttpSessionIdResolver;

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
                    if ("sessionRedisTemplate".equals(beanName) && bean instanceof RedisTemplate<?, ?> template) {
                        RedisSerializer<Object> serializer = serializerProvider.getIfAvailable();
                        if (serializer != null) {
                            @SuppressWarnings("unchecked")
                            RedisTemplate<Object, Object> objectTemplate = (RedisTemplate<Object, Object>) template;
                            objectTemplate.setDefaultSerializer(serializer);
                            objectTemplate.setValueSerializer(serializer);
                            objectTemplate.setHashValueSerializer(serializer);
                        }
                    }
                    return bean;
                }
            };
        }

        @Bean
        public static BeanPostProcessor resilientRedisIndexedSessionRepositoryPostProcessor() {
            return new BeanPostProcessor() {
                @Override
                public Object postProcessAfterInitialization(Object bean, String beanName) throws BeansException {
                    if ("sessionRepository".equals(beanName)
                            && bean instanceof RedisIndexedSessionRepository repo
                            && !AopUtils.isAopProxy(bean)) {
                        try {
                            ProxyFactory pf = new ProxyFactory(repo);
                            pf.setProxyTargetClass(true);
                            pf.addAdvice((MethodInterceptor) invocation -> {
                                String methodName = invocation.getMethod().getName();
                                Object[] args = invocation.getArguments();
                                if ("findById".equals(methodName) && args.length == 1 && args[0] instanceof String id) {
                                    try {
                                        return invocation.proceed();
                                    } catch (SerializationException | IllegalStateException ex) {
                                        log.warn("Security warning [SESSION_INVALID_MAPPED]: treating session as invalid/expired ({})",
                                                ex.getClass().getSimpleName());
                                        try {
                                            repo.deleteById(id);
                                        } catch (RuntimeException ignored) {
                                            // Evita mascarar a invalidação caso a chave já tenha expirado/removido
                                        }
                                        return null;
                                    }
                                }
                                return invocation.proceed();
                            });
                            return pf.getProxy();
                        } catch (RuntimeException ex) {
                            log.warn("Could not proxy RedisIndexedSessionRepository; falling back to direct bean ({})",
                                    ex.getClass().getSimpleName());
                            return bean;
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
                return null;
            }
        }
    }
}