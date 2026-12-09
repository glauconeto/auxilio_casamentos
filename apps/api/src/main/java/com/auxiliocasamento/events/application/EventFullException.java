package com.auxiliocasamento.events.application;

import com.auxiliocasamento.shared.api.ApiException;
import org.springframework.http.HttpStatus;

/** Convite ou aceite em evento que já tem dois membros → 409 {@code EVENT_FULL} (spec {@code events.md} §4 e §5). */
public class EventFullException extends ApiException {

    public EventFullException() {
        super(HttpStatus.CONFLICT, "EVENT_FULL", "O evento já tem o número máximo de membros");
    }
}
