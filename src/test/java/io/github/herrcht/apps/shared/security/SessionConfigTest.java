package io.github.herrcht.apps.shared.security;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.serializer.RedisSerializer;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

class SessionConfigTest {

    @Test
    void resilientSerializer_returnsNullOnEmptyOrNullBytes() {
        var serializer = new SessionConfig.ResilientJdkRedisSerializer();

        assertThat(serializer.deserialize(null)).isNull();
        assertThat(serializer.deserialize(new byte[0])).isNull();
    }

    @Test
    void resilientSerializer_returnsNullInsteadOfThrowingOnCorruptedPayload() {
        var serializer = new SessionConfig.ResilientJdkRedisSerializer();
        byte[] corrupted = "not-a-valid-java-serialized-object".getBytes(StandardCharsets.UTF_8);

        assertThatCode(() -> {
            Object result = serializer.deserialize(corrupted);
            assertThat(result).isNull();
        }).doesNotThrowAnyException();
    }

    @Test
    void resilientSerializer_roundTripsValidSerializableObject() {
        var serializer = new SessionConfig.ResilientJdkRedisSerializer();
        String original = "session-payload-ok";

        byte[] bytes = serializer.serialize(original);
        Object restored = serializer.deserialize(bytes);

        assertThat(restored).isEqualTo(original);
    }

    @Test
    void postProcessor_updatesOnlySessionRedisTemplateSerializers() {
        SessionConfig.RedisSessionConfig redisConfig = new SessionConfig.RedisSessionConfig();
        RedisSerializer<Object> customSerializer = redisConfig.springSessionDefaultRedisSerializer();

        StaticListableBeanFactory beanFactory = new StaticListableBeanFactory();
        beanFactory.addBean("springSessionDefaultRedisSerializer", customSerializer);
        ObjectProvider<RedisSerializer<Object>> provider =
                beanFactory.getBeanProvider(
                        org.springframework.core.ResolvableType.forClassWithGenerics(
                                RedisSerializer.class, Object.class
                        )
                );

        BeanPostProcessor postProcessor = SessionConfig.RedisSessionConfig
                .sessionRedisTemplateSerializerPostProcessor(provider);

        @SuppressWarnings("unchecked")
        RedisTemplate<Object, Object> sessionTemplate = new RedisTemplate<>();
        @SuppressWarnings("unchecked")
        RedisTemplate<Object, Object> otherTemplate = new RedisTemplate<>();

        postProcessor.postProcessAfterInitialization(otherTemplate, "otherRedisTemplate");
        postProcessor.postProcessAfterInitialization(sessionTemplate, "sessionRedisTemplate");

        assertThat(sessionTemplate.getDefaultSerializer()).isSameAs(customSerializer);
        assertThat(sessionTemplate.getValueSerializer()).isSameAs(customSerializer);
        assertThat(sessionTemplate.getHashValueSerializer()).isSameAs(customSerializer);

        assertThat(otherTemplate.getDefaultSerializer()).isNotSameAs(customSerializer);
    }
}