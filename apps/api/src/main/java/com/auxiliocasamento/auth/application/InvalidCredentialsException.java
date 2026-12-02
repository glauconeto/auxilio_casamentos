package com.auxiliocasamento.auth.application;

import com.auxiliocasamento.shared.api.ApiException;
import org.springframework.http.HttpStatus;

/**
 * Login com e-mail inexistente, senha incorreta ou conta inativa → 401.
 *
 * <p>Mensagem única de propósito: nunca revelar <em>qual</em> dos três casos
 * ocorreu (evita enumeração de e-mails — spec {@code auth.md} §6.8).
 */
public class InvalidCredentialsException extends ApiException {

    public InvalidCredentialsException() {
        super(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Credenciais inválidas");
    }
}
