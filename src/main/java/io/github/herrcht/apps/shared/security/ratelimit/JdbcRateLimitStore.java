package io.github.herrcht.apps.shared.security.ratelimit;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
@ConditionalOnProperty(name = "herrcht.server.rate-limit.store", havingValue = "jdbc")
@RequiredArgsConstructor
public class JdbcRateLimitStore implements RateLimitStore {

    private final JdbcTemplate jdbcTemplate;

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public int incrementAndGet(String key, long windowMinute) {
        // 1. Tenta atualizar na mesma janela
        int updated = jdbcTemplate.update(
                "UPDATE rate_limit_buckets SET request_count = request_count + 1 WHERE bucket_key = ? AND window_minute = ?",
                key, windowMinute
        );
        if (updated > 0) {
            return queryCount(key);
        }

        // 2. Se a janela virou, reseta o contador para 1
        int reset = jdbcTemplate.update(
                "UPDATE rate_limit_buckets SET window_minute = ?, request_count = 1 WHERE bucket_key = ? AND window_minute <> ?",
                windowMinute, key, windowMinute
        );
        if (reset > 0) {
            return 1;
        }

        // 3. Primeiro acesso desse IP: insere registro
        try {
            jdbcTemplate.update(
                    "INSERT INTO rate_limit_buckets (bucket_key, window_minute, request_count) VALUES (?, ?, 1)",
                    key, windowMinute
            );
            return 1;
        } catch (DuplicateKeyException ex) {
            // Concorrência simultânea na inserção inicial: incrementa novamente
            jdbcTemplate.update(
                    "UPDATE rate_limit_buckets SET request_count = request_count + 1 WHERE bucket_key = ? AND window_minute = ?",
                    key, windowMinute
            );
            return queryCount(key);
        }
    }

    private int queryCount(String key) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT request_count FROM rate_limit_buckets WHERE bucket_key = ?",
                Integer.class,
                key
        );
        return count != null ? count : 1;
    }
}