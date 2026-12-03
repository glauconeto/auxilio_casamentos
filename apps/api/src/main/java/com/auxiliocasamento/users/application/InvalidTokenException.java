package com.auxiliocasamento.users.application;

import com.auxiliocasamento.shared.api.ApiException;
import org.springframework.http.HttpStatus;

/**
 * Access token válido de uma conta que não existe mais, em
 * {@code GET/PATCH /users/me} → 401 {@code INVALID_TOKEN}
 * (spec {@code users.md} §4 e §9).
 *
 * <p>Diferente do caminho da cadeia de filtros (que responde
 * {@code UNAUTHORIZED}), aqui o JWT é válido e a recusa vem da ausência da
 * linha da conta.
 */
public class InvalidTokenException extends ApiException {

    public InvalidTokenException() {
        super(HttpStatus.UNAUTHORIZED, "INVALID_TOKEN", "Access token inválido ou expirado");
    }
}
