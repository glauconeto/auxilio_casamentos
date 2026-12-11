package com.auxiliocasamento.events.api;

import java.math.BigDecimal;

/** Resumo orçamentário devolvido pela porta do dashboard (events.md §3). */
public record BudgetMetricsData(BigDecimal planned, BigDecimal spent, BigDecimal remaining, int percentUsed) {}
