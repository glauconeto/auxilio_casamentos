package com.auxiliocasamento.guests.application;

import com.auxiliocasamento.shared.api.ApiException;
import org.springframework.http.HttpStatus;

/** Grupo inexistente ou de outro evento (spec {@code guests.md} §8). */
public class GuestGroupNotFoundException extends ApiException {

    public GuestGroupNotFoundException() {
        super(HttpStatus.NOT_FOUND, "NOT_FOUND", "Grupo de convidados não encontrado");
    }
}
