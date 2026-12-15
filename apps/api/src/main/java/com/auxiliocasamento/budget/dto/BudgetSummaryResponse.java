package com.auxiliocasamento.budget.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.List;

/** Resumo do orçamento do evento (spec {@code budget.md} §3). */
@Schema(description = "Planejado, gasto, restante, categorias e despesas a vencer")
public record BudgetSummaryResponse(
        BigDecimal totalPlanned,
        BigDecimal totalSpent,
        BigDecimal totalRemaining,
        int percentUsed,
        List<BudgetCategoryResponse> categories,
        List<ExpenseSummary> upcomingDue) {}
