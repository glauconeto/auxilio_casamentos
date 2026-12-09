package com.auxiliocasamento.events.application;

import com.auxiliocasamento.shared.api.ApiException;
import org.springframework.http.HttpStatus;

/** Membro único tentando sair do evento → 409 {@code LAST_MEMBER} (spec {@code events.md} §5, regra 2). */
public class LastMemberException extends ApiException {

    public LastMemberException() {
        super(HttpStatus.CONFLICT, "LAST_MEMBER", "Você é o único membro do evento; para deixá-lo, apague o evento");
    }
}
