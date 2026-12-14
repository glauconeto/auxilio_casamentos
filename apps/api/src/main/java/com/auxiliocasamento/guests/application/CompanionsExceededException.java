package com.auxiliocasamento.guests.application;

import com.auxiliocasamento.shared.api.ApiException;
import org.springframework.http.HttpStatus;

/** Acompanhantes informados acima do permitido (spec {@code guests.md} §5, regra 3). */
public class CompanionsExceededException extends ApiException {

    public CompanionsExceededException() {
        super(HttpStatus.UNPROCESSABLE_ENTITY, "COMPANIONS_EXCEEDED", "Acompanhantes acima do permitido");
    }
}
