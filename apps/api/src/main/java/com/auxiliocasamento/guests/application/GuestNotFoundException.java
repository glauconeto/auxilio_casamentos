package com.auxiliocasamento.guests.application;

import com.auxiliocasamento.shared.api.ApiException;
import org.springframework.http.HttpStatus;

/** Convidado inexistente ou de outro evento (spec {@code guests.md} §8). */
public class GuestNotFoundException extends ApiException {

    public GuestNotFoundException() {
        super(HttpStatus.NOT_FOUND, "NOT_FOUND", "Convidado não encontrado");
    }
}
