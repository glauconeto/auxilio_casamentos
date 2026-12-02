package com.auxiliocasamento.auth.infrastructure;

import com.auxiliocasamento.auth.application.LoginRateLimitExceededException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;

/**
 * Rate limiting de login: 10 tentativas por minuto por IP (spec {@code auth.md} §5).
 *
 * <p>Janela fixa no Redis: a chave {@code ratelimit:login:{janela}:{ip}} é
 * incrementada a cada tentativa (sucesso ou falha) e a janela muda a cada
 * {@code window-seconds}. Contar <em>antes</em> da checagem de credenciais
 * protege o {@code BCrypt} contra força bruta.
 *
 * <p>Como o contador fica no Redis, o limite vale entre instâncias — é a mesma
 * stack de cache/fila já usada pelo projeto (compose: serviço {@code redis}).
 */
@Component
public class LoginRateLimiter {

    static final String KEY_PREFIX = "ratelimit:login:";

    private final StringRedisTemplate redis;
    private final long maxAttempts;
    private final Duration window;

    public LoginRateLimiter(
            StringRedisTemplate redis,
            @Value("${app.security.login-rate-limit.max-attempts:10}") long maxAttempts,
            @Value("${app.security.login-rate-limit.window-seconds:60}") long windowSeconds) {
        this.redis = redis;
        this.maxAttempts = maxAttempts;
        this.window = Duration.ofSeconds(windowSeconds);
    }

    /**
     * Consome uma tentativa da janela do IP.
     *
     * @throws LoginRateLimitExceededException se a janela estourou (429)
     */
    public void check(String ip) {
        String key = KEY_PREFIX + windowIndex() + ":" + ip;
        Long attempts = redis.opsForValue().increment(key);
        // TTL higiênico: a janela já muda o índice da chave; isso só limita o lixo
        redis.expire(key, window);
        if (attempts != null && attempts > maxAttempts) {
            throw new LoginRateLimitExceededException();
        }
    }

    private long windowIndex() {
        return Instant.now().getEpochSecond() / window.toSeconds();
    }
}
