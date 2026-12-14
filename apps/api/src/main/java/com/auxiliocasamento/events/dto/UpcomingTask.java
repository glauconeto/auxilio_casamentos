package com.auxiliocasamento.events.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.UUID;

/** Próxima tarefa no dashboard (spec {@code events.md} §3). */
@Schema(description = "Tarefa próxima do cronograma")
public record UpcomingTask(UUID id, String title, LocalDate dueDate, String assignee) {}
