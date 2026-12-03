package com.auxiliocasamento.auth.application;

import com.auxiliocasamento.shared.api.ApiException;
import org.springframework.http.HttpStatus;

/**
 * Mais que o limite de tentativas de login do IP → 429 (spec {@code auth.md} §5).
 *
 * <p>Janela fixa de 10 tentativas de login por minuto por IP, contada no
 * Redis (ver {@code LoginRateLimiter}).
 */
public class LoginRateLimitExceededException extends ApiException {

    public LoginRateLimitExceededException() {
        super(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED",
                "Muitas tentativas de login. Tente novamente em instantes.");
    }
}
