package com.auxiliocasamento.auth.application;

import com.auxiliocasamento.shared.api.ApiException;
import org.springframework.http.HttpStatus;

/**
 * Access token (JWT) ausente, malformado, assinatura inválida ou expirado → 401.
 *
 * <p>Estende {@link ApiException} para que, se alguma vez escapar da cadeia de
 * filtros (que a trata antes), o envelope da API continue correto.
 */
public class InvalidTokenException extends ApiException {

    public InvalidTokenException(String message) {
        super(HttpStatus.UNAUTHORIZED, "INVALID_TOKEN", message);
    }

    public InvalidTokenException(String message, Throwable cause) {
        super(HttpStatus.UNAUTHORIZED, "INVALID_TOKEN", message, cause);
    }
}
