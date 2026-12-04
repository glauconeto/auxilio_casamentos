package com.auxiliocasamento.users.application;

import com.auxiliocasamento.shared.api.ApiException;
import org.springframework.http.HttpStatus;

/**
 * Senha de confirmação incorreta no {@code DELETE /users/me} → 401
 * {@code INVALID_CREDENTIALS} (spec {@code users.md} §4 e §9).
 *
 * <p>Mensagem idêntica à do login ({@code auth} {@code InvalidCredentialsException}):
 * o {@code users} não importa a exceção do {@code auth} (ciclo entre módulos),
 * então repete código e mensagem.
 */
public class InvalidPasswordException extends ApiException {

    public InvalidPasswordException() {
        super(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Credenciais inválidas");
    }
}
