package com.auxiliocasamento.shared.api;

import java.util.Map;
import org.springframework.http.HttpStatus;

/**
 * Limite de requisições por IP excedido em endpoint público → 429
 * (spec {@code api.md} §8), com header {@code Retry-After} em segundos.
 *
 * <p>Vive no {@code shared} porque é usado por {@code auth} e {@code guests};
 * o código de erro e o header fazem parte do contrato comum da API.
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
