package com.auxiliocasamento.auth.application;

/**
 * Refresh token desconhecido, expirado ou já revogado → 401.
 *
 * <p>Mensagem genérica de propósito: nunca revelar qual dos três casos ocorreu
 * (evita enumeração de tokens/usuários).
 */
public class InvalidRefreshTokenException extends RuntimeException {

    public InvalidRefreshTokenException() {
        super("Refresh token inválido");
    }

    public InvalidRefreshTokenException(String message) {
        super(message);
    }

    public InvalidRefreshTokenException(String message, Throwable cause) {
        super(message, cause);
    }
}
