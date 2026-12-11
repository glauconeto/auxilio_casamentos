package com.auxiliocasamento.guests.application;

import com.auxiliocasamento.shared.api.ApiException;
import org.springframework.http.HttpStatus;

/** Evento inexistente ou pessoa não membro: 404, sem revelar qual dos dois. */
public class EventAccessDeniedException extends ApiException {

    public EventAccessDeniedException() {
        super(HttpStatus.NOT_FOUND, "EVENT_NOT_FOUND", "Evento não encontrado");
    }
}
