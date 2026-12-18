package io.github.herrcht.apps.shared.security.ratelimit;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Component
@ConditionalOnProperty(name = "herrcht.server.rate-limit.store", havingValue = "redis")
@RequiredArgsConstructor
public class RedisRateLimitStore implements RateLimitStore {

    private final StringRedisTemplate redisTemplate;

    @Override
    public int incrementAndGet(String key, long windowMinute) {
        String redisKey = "herrcht:ratelimit:" + key + ":" + windowMinute;
        Long count = redisTemplate.opsForValue().increment(redisKey);
        if (count != null && count == 1L) {
            redisTemplate.expire(redisKey, Duration.ofSeconds(65));
        }
        return count != null ? count.intValue() : 1;
    }
}