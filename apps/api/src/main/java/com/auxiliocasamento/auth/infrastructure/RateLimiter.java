package com.auxiliocasamento.auth.infrastructure;

import com.auxiliocasamento.auth.application.RateLimitExceededException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.Objects;

/**
 * Rate limiting de endpoints públicos por IP — janela fixa no Redis
 * (spec {@code api.md} §8: login 10/min, registro 5/min).
 *
 * <p>A chave {@code ratelimit:{escopo}:{janela}:{ip}} é incrementada a cada
 * requisição e a janela muda a cada {@code window-seconds} do escopo. No login
 * a contagem acontece <em>antes</em> da checagem de credenciais, protegendo o
 * {@code BCrypt} contra força bruta.
 *
 * <p>Como o contador fica no Redis, o limite vale entre instâncias — é a mesma
 * stack de cache/fila já usada pelo projeto (compose: serviço {@code redis}).
 */
@Component
public class RateLimiter {

    static final String KEY_PREFIX = "ratelimit:";

    private final StringRedisTemplate redis;
    private final Clock clock;
    private final Map<String, Limit> limits;

    public RateLimiter(
            StringRedisTemplate redis,
            Clock clock,
            @Value("${app.security.rate-limits.login.max-attempts:10}") long loginMaxAttempts,
            @Value("${app.security.rate-limits.login.window-seconds:60}") long loginWindowSeconds,
            @Value("${app.security.rate-limits.register.max-attempts:5}") long registerMaxAttempts,
            @Value("${app.security.rate-limits.register.window-seconds:60}") long registerWindowSeconds) {
        this.redis = redis;
        this.clock = clock;
        this.limits = Map.of(
                "login", new Limit(loginMaxAttempts, Duration.ofSeconds(loginWindowSeconds)),
                "register", new Limit(registerMaxAttempts, Duration.ofSeconds(registerWindowSeconds)));
    }

    /**
     * Consome uma requisição da janela do IP no escopo dado.
     *
     * @param scope escopo configurado ({@code login} ou {@code register})
     * @param ip    cliente (o controller resolve {@code X-Forwarded-For})
     * @throws RateLimitExceededException se a janela estourou (429)
     */
    public void check(String scope, String ip) {
        Limit limit = Objects.requireNonNull(limits.get(scope), "Escopo de rate limit desconhecido: " + scope);
        String key = KEY_PREFIX + scope + ":" + windowIndex(limit) + ":" + ip;
        Long attempts = redis.opsForValue().increment(key);
        // TTL higiênico: a janela já muda o índice da chave; isso só limita o lixo
        redis.expire(key, limit.window());
        if (attempts != null && attempts > limit.maxAttempts()) {
            long windowSeconds = limit.window().toSeconds();
            long retryAfter = windowSeconds - (clock.instant().getEpochSecond() % windowSeconds);
            throw new RateLimitExceededException(retryAfter);
        }
    }

    private long windowIndex(Limit limit) {
        return clock.instant().getEpochSecond() / limit.window().toSeconds();
    }

    private record Limit(long maxAttempts, Duration window) {
    }
}
