package com.auxiliocasamento.auth.application;

import com.auxiliocasamento.shared.api.ApiException;
import java.util.Map;
import org.springframework.http.HttpStatus;

/**
 * Mais que o limite de requisições do IP em endpoint público → 429
 * (spec {@code api.md} §8: login 10/min, registro 5/min), com header
 * {@code Retry-After} indicando os segundos até a janela expirar.
 *
 * <p>Janela fixa por escopo no Redis (ver {@code RateLimiter}).
 */
public class RateLimitExceededException extends ApiException {

    public RateLimitExceededException(long retryAfterSeconds) {
        super(
                HttpStatus.TOO_MANY_REQUESTS,
                "RATE_LIMITED",
                "Muitas requisições. Tente novamente em instantes.",
                Map.of("Retry-After", String.valueOf(Math.max(1, retryAfterSeconds))));
    }
}
