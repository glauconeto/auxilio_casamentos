package com.auxiliocasamento.events.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Evento (spec {@code events.md} §3). */
public record EventResponse(
        UUID id,
        String title,

        @Schema(description = "null quando não há descrição")
        String description,

        @Schema(description = "null quando não há data") LocalDate weddingDate,

        @Schema(description = "Dias até o casamento no fuso configurado; negativo depois dele; null sem data")
        Integer daysUntilWedding,

        List<EventLocationResponse> locations,
        Instant createdAt) {}
