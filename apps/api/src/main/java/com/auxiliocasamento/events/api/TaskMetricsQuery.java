package com.auxiliocasamento.events.api;

import java.util.UUID;

/** Porta de métricas de tarefas para o dashboard (events.md §5). */
public interface TaskMetricsQuery {

    TaskMetricsData getMetrics(UUID eventId);
}
