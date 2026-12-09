package com.auxiliocasamento.events.application;

import com.auxiliocasamento.shared.api.ApiException;
import org.springframework.http.HttpStatus;

/** Membro com papel insuficiente → 403 {@code INSUFFICIENT_ROLE} (spec {@code events.md} §6 e §10). */
public class InsufficientRoleException extends ApiException {

    public InsufficientRoleException() {
        super(HttpStatus.FORBIDDEN, "INSUFFICIENT_ROLE", "Papel insuficiente para esta operação");
    }
}
