package com.auxiliocasamento.events.application;

import com.auxiliocasamento.shared.api.ApiException;
import org.springframework.http.HttpStatus;

/**
 * Evento inexistente ou de que a pessoa não é membro → 404 {@code EVENT_NOT_FOUND},
 * com o mesmo corpo nos dois casos (spec {@code events.md} §4 e §10).
 */
public class EventNotFoundException extends ApiException {

    public EventNotFoundException() {
        super(HttpStatus.NOT_FOUND, "EVENT_NOT_FOUND", "Evento não encontrado");
    }
}
