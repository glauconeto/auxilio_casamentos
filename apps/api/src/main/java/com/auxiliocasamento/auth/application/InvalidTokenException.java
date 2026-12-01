package com.auxiliocasamento.auth.application;

/**
 * Access token (JWT) ausente, malformado, assinatura inválida ou expirado → 401.
 */
public class InvalidTokenException extends RuntimeException {

    public InvalidTokenException(String message) {
        super(message);
    }

    public InvalidTokenException(String message, Throwable cause) {
        super(message, cause);
    }
}
