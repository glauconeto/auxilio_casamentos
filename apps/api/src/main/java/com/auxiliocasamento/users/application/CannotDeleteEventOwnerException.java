package com.auxiliocasamento.users.application;

import com.auxiliocasamento.shared.api.ApiException;
import org.springframework.http.HttpStatus;

/**
 * Exclusão de conta de quem é titular de algum evento → 409
 * {@code ACCOUNT_OWNS_EVENTS} (spec {@code users.md} §4 e §9; ADR-008).
 *
 * <p>Vale também quando a titularidade surge entre a verificação e o
 * {@code DELETE}: a violação da chave estrangeira {@code RESTRICT} é mapeada
 * para esta exceção.
 */
public class CannotDeleteEventOwnerException extends ApiException {

    public CannotDeleteEventOwnerException() {
        super(
                HttpStatus.CONFLICT,
                "ACCOUNT_OWNS_EVENTS",
                "A conta é titular de um evento; transfira a titularidade ou apague o evento antes de excluir a conta");
    }
}
