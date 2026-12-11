package com.auxiliocasamento.events.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Resumo do evento para o dashboard (spec {@code events.md} §3). */
@Schema(description = "Resumo agregado do evento")
public record DashboardResponse(
        UUID eventId,
        LocalDate weddingDate,
        Integer daysUntilWedding,
        GuestMetrics guests,
        BudgetMetrics budget,
        List<UpcomingTask> upcomingTasks,
        List<Alert> alerts) {}
