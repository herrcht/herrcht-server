package io.github.herrcht.apps.shared.security.ratelimit;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@Component
@ConditionalOnProperty(name = "herrcht.server.rate-limit.store", havingValue = "memory", matchIfMissing = true)
public class InMemoryRateLimitStore implements RateLimitStore {

    private final Map<String, WindowCounter> counters = new ConcurrentHashMap<>();

    @Override
    public int incrementAndGet(String key, long windowMinute) {
        if (counters.size() > 10_000) {
            counters.entrySet().removeIf(entry -> entry.getValue().windowMinute() < windowMinute);
        }

        WindowCounter counter = counters.compute(key, (k, existing) -> {
            if (existing == null || existing.windowMinute() != windowMinute) {
                return new WindowCounter(windowMinute, new AtomicInteger(1));
            }
            existing.count().incrementAndGet();
            return existing;
        });

        return counter.count().get();
    }

    private record WindowCounter(long windowMinute, AtomicInteger count) {
    }
}