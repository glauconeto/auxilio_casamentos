package com.auxiliocasamento.shared.infrastructure;

import com.auxiliocasamento.shared.api.RateLimitExceededException;
import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.Objects;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Rate limiting de endpoints públicos por IP — janela fixa no Redis
 * (spec {@code api.md} §8: login 10/min, registro 5/min, RSVP 5/min).
 *
 * <p>A chave {@code ratelimit:{escopo}:{janela}:{ip}} é incrementada a cada
 * requisição e a janela muda a cada {@code window-seconds} do escopo. Como o
 * contador fica no Redis, o limite vale entre instâncias.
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
            @Value("${app.security.rate-limits.register.window-seconds:60}") long registerWindowSeconds,
            @Value("${app.security.rate-limits.rsvp.max-attempts:5}") long rsvpMaxAttempts,
            @Value("${app.security.rate-limits.rsvp.window-seconds:60}") long rsvpWindowSeconds) {
        this.redis = redis;
        this.clock = clock;
        this.limits = Map.of(
                "login", new Limit(loginMaxAttempts, Duration.ofSeconds(loginWindowSeconds)),
                "register", new Limit(registerMaxAttempts, Duration.ofSeconds(registerWindowSeconds)),
                "rsvp", new Limit(rsvpMaxAttempts, Duration.ofSeconds(rsvpWindowSeconds)));
    }

    /**
     * Consome uma requisição da janela do IP no escopo dado.
     *
     * @param scope escopo configurado ({@code login}, {@code register} ou {@code rsvp})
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

    private record Limit(long maxAttempts, Duration window) {}
}
