package com.auxiliocasamento.auth.application;

import com.auxiliocasamento.shared.api.ApiException;
import org.springframework.http.HttpStatus;

/**
 * Refresh token desconhecido, expirado ou já revogado → 401.
 *
 * <p>Mensagem genérica de propósito: nunca revelar qual dos três casos ocorreu
 * (evita enumeração de tokens/usuários — spec {@code auth.md} §6.8).
 */
public class InvalidRefreshTokenException extends ApiException {

    public InvalidRefreshTokenException() {
        super(HttpStatus.UNAUTHORIZED, "INVALID_REFRESH_TOKEN", "Refresh token inválido");
    }

    public InvalidRefreshTokenException(String message) {
        super(HttpStatus.UNAUTHORIZED, "INVALID_REFRESH_TOKEN", message);
    }

    public InvalidRefreshTokenException(String message, Throwable cause) {
        super(HttpStatus.UNAUTHORIZED, "INVALID_REFRESH_TOKEN", message, cause);
    }
}
