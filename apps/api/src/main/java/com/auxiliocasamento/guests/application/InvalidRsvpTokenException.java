package com.auxiliocasamento.guests.application;

import com.auxiliocasamento.shared.api.ApiException;
import org.springframework.http.HttpStatus;

/** Token de RSVP inexistente ou vencido (spec {@code guests.md} §8). */
public class InvalidRsvpTokenException extends ApiException {

    public InvalidRsvpTokenException() {
        super(HttpStatus.UNAUTHORIZED, "INVALID_RSVP_TOKEN", "Convite inválido ou expirado");
    }
}
