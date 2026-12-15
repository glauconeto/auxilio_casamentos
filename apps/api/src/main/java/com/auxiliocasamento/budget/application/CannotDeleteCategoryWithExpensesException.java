package com.auxiliocasamento.budget.application;

import com.auxiliocasamento.shared.api.ApiException;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;

/**
 * Categoria com despesas vinculadas não pode ser removida
 * (spec {@code budget.md} §5, regra 5): o envelope traz as despesas em
 * {@code error.details}.
 */
public class CannotDeleteCategoryWithExpensesException extends ApiException {

    public CannotDeleteCategoryWithExpensesException(List<Map<String, Object>> expenses) {
        super(HttpStatus.CONFLICT, "BUDGET_CATEGORY_HAS_EXPENSES", "Categoria possui despesas vinculadas", expenses);
    }
}
