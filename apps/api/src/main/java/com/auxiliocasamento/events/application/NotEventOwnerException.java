package com.auxiliocasamento.events.application;

import com.auxiliocasamento.shared.api.ApiException;
import org.springframework.http.HttpStatus;

/** Membro que não é titular em rota de titular → 403 {@code NOT_EVENT_OWNER} (spec {@code events.md} §6). */
public class NotEventOwnerException extends ApiException {

    public NotEventOwnerException() {
        super(HttpStatus.FORBIDDEN, "NOT_EVENT_OWNER", "Somente o titular do evento pode fazer isso");
    }
}
