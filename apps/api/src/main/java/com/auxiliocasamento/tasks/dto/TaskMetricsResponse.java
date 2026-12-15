package com.auxiliocasamento.tasks.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/** Métricas de tarefas (spec {@code tasks.md} §3). */
@Schema(description = "Contadores de tarefas do evento")
public record TaskMetricsResponse(
        int total, int done, int inProgress, int todo, int overdue, List<UpcomingTaskSummary> upcoming) {}
