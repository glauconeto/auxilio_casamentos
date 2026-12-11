package com.auxiliocasamento.guests.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** Métricas agregadas para o dashboard (spec {@code guests.md} §3). */
@Schema(description = "Resumo de convidados e confirmados do evento")
public record GuestMetricsResponse(
        @Schema(example = "120") int total,
        @Schema(example = "80") int confirmed,
        @Schema(example = "10") int declined,
        @Schema(example = "30") int pending,
        @Schema(example = "95") int totalSeats) {}
