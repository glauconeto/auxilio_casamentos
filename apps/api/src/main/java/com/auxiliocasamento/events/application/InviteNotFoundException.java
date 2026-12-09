package com.auxiliocasamento.events.application;

import com.auxiliocasamento.shared.api.ApiException;
import org.springframework.http.HttpStatus;

/** Convite inexistente, vencido, revogado, substituído ou já usado → 404 {@code INVITE_NOT_FOUND} (spec {@code events.md} §4). */
public class InviteNotFoundException extends ApiException {

    public InviteNotFoundException() {
        super(HttpStatus.NOT_FOUND, "INVITE_NOT_FOUND", "Convite não encontrado");
    }
}
