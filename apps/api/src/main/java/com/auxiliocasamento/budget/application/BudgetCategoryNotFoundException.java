package com.auxiliocasamento.budget.application;

import com.auxiliocasamento.shared.api.ApiException;
import org.springframework.http.HttpStatus;

/** Categoria inexistente ou de outro evento (spec {@code budget.md} §9). */
public class BudgetCategoryNotFoundException extends ApiException {

    public BudgetCategoryNotFoundException() {
        super(HttpStatus.NOT_FOUND, "NOT_FOUND", "Categoria de orçamento não encontrada");
    }
}
