package com.auxiliocasamento.budget.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.UUID;

/** Categoria com o realizado (spec {@code budget.md} §3). */
@Schema(description = "Categoria de gasto com planejado e realizado")
public record BudgetCategoryResponse(
        UUID id,
        String name,
        BigDecimal plannedAmount,
        BigDecimal spentAmount,
        BigDecimal remainingAmount,
        boolean overBudget,
        String color,
        int sortOrder) {}
