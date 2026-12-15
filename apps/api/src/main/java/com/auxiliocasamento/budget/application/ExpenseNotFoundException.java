package com.auxiliocasamento.budget.application;

import com.auxiliocasamento.shared.api.ApiException;
import org.springframework.http.HttpStatus;

/** Despesa inexistente ou de outro evento (spec {@code budget.md} §9). */
public class ExpenseNotFoundException extends ApiException {

    public ExpenseNotFoundException() {
        super(HttpStatus.NOT_FOUND, "NOT_FOUND", "Despesa não encontrada");
    }
}
