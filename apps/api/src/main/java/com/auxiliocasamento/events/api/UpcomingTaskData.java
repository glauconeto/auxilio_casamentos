package com.auxiliocasamento.events.api;

import java.time.LocalDate;
import java.util.UUID;

/** Tarefa próxima devolvida pela porta do dashboard (events.md §3). */
public record UpcomingTaskData(UUID id, String title, LocalDate dueDate, String assignee) {}
