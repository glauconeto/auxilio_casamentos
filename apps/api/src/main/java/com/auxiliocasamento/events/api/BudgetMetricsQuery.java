package com.auxiliocasamento.events.api;

import java.util.UUID;

/** Porta de métricas de orçamento para o dashboard (events.md §5). */
public interface BudgetMetricsQuery {

    BudgetMetricsData getMetrics(UUID eventId);
}
