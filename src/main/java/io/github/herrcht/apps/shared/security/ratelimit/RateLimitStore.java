package io.github.herrcht.apps.shared.security.ratelimit;

public interface RateLimitStore {
    /**
     * Incrementa o contador para a chave e janela (minuto) atuais e retorna a contagem atualizada.
     */
    int incrementAndGet(String key, long windowMinute);
}