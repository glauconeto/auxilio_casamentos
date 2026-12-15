package com.auxiliocasamento.tasks.dto;

import com.auxiliocasamento.tasks.domain.TaskPriority;
import com.auxiliocasamento.tasks.domain.TaskStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.UUID;

/** Corpo de `POST /events/{eventId}/tasks` (spec {@code tasks.md} §3). */
@Schema(description = "Dados para criar uma tarefa")
public record CreateTaskRequest(
        @Schema(description = "Título", example = "Contratar fotógrafo") @NotBlank @Size(max = 255)
        String title,

        @Schema(description = "Descrição") @Size(max = 2000) String description,

        @Schema(description = "Responsável (membro do evento)")
        UUID assigneeId,

        @Schema(description = "Prazo") LocalDate dueDate,

        @Schema(description = "Status inicial", example = "TODO") @NotNull
        TaskStatus status,

        @Schema(description = "Prioridade", example = "MEDIUM") @NotNull
        TaskPriority priority,

        @Schema(description = "Ordem manual", example = "0") int sortOrder) {}
