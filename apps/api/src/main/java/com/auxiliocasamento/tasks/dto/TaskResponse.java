package com.auxiliocasamento.tasks.dto;

import com.auxiliocasamento.tasks.domain.TaskPriority;
import com.auxiliocasamento.tasks.domain.TaskStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Tarefa devolvida pela API (spec {@code tasks.md} §3). */
@Schema(description = "Tarefa do evento")
public record TaskResponse(
        UUID id,
        String title,
        String description,
        AssigneeSummary assignee,
        LocalDate dueDate,
        boolean overdue,
        TaskStatus status,
        TaskPriority priority,
        int sortOrder,
        Instant createdAt) {}
