package com.auxiliocasamento.tasks.dto;

import com.auxiliocasamento.tasks.domain.TaskPriority;
import com.auxiliocasamento.tasks.domain.TaskStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Corpo de `PATCH /events/{eventId}/tasks/{taskId}` (spec {@code tasks.md} §3).
 *
 * <p>Campo ausente ou {@code null} preserva o valor atual; apenas valores não
 * nulos são aplicados.
 */
@Schema(description = "Atualização parcial de uma tarefa")
public record UpdateTaskRequest(
        @Schema(description = "Título") @Size(max = 255) String title,
        @Schema(description = "Descrição") @Size(max = 2000) String description,

        @Schema(description = "Responsável (membro do evento)")
        UUID assigneeId,

        @Schema(description = "Prazo") LocalDate dueDate,
        @Schema(description = "Status") TaskStatus status,
        @Schema(description = "Prioridade") TaskPriority priority,
        @Schema(description = "Ordem manual") Integer sortOrder) {}
