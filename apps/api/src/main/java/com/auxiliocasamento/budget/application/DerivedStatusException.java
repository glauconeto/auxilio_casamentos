package com.auxiliocasamento.budget.application;

import com.auxiliocasamento.shared.api.ApiException;
import org.springframework.http.HttpStatus;

/** {@code OVERDUE} é calculado e não pode ser enviado no corpo (spec {@code budget.md} §2). */
public class DerivedStatusException extends ApiException {

    public DerivedStatusException() {
        super(HttpStatus.UNPROCESSABLE_ENTITY, "VALIDATION_ERROR", "OVERDUE é calculado; envie PENDING ou PAID");
    }
}
