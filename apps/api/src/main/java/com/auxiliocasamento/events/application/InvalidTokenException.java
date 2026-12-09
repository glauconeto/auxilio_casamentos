package com.auxiliocasamento.events.application;

import com.auxiliocasamento.shared.api.ApiException;
import org.springframework.http.HttpStatus;

/**
 * Access token válido de conta que não existe mais → 401 {@code INVALID_TOKEN}
 * (spec {@code events.md} §4), como no {@code users}.
 */
public class InvalidTokenException extends ApiException {

    public InvalidTokenException() {
        super(HttpStatus.UNAUTHORIZED, "INVALID_TOKEN", "Access token inválido ou expirado");
    }
}
