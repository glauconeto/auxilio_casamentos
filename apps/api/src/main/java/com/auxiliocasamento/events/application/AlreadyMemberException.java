package com.auxiliocasamento.events.application;

import com.auxiliocasamento.shared.api.ApiException;
import org.springframework.http.HttpStatus;

/** Aceite de convite por quem já é membro → 409 {@code ALREADY_MEMBER} (spec {@code events.md} §4). */
public class AlreadyMemberException extends ApiException {

    public AlreadyMemberException() {
        super(HttpStatus.CONFLICT, "ALREADY_MEMBER", "Você já é membro deste evento");
    }
}
