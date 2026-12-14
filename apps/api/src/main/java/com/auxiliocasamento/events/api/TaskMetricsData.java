package com.auxiliocasamento.events.api;

/** Contadores de tarefas devolvidos pela porta do dashboard (tasks.md §3). */
public record TaskMetricsData(int total, int done, int inProgress, int todo, int overdue) {}
