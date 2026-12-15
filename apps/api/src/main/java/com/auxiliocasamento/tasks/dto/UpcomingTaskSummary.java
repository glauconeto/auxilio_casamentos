package com.auxiliocasamento.tasks.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.UUID;

/** Próxima tarefa nas métricas (spec {@code tasks.md} §3). */
@Schema(description = "Tarefa próxima do prazo")
public record UpcomingTaskSummary(UUID id, String title, LocalDate dueDate, AssigneeSummary assignee) {}
