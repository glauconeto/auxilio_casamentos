package com.auxiliocasamento.events.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.time.LocalDate;

/** Prévia do convite antes do aceite (spec {@code events.md} §3). */
public record InvitePreviewResponse(
        String eventTitle,
        @Schema(description = "null quando não há data") LocalDate weddingDate,

        @Schema(description = "Nome de quem gerou o convite")
        String invitedBy,

        Instant expiresAt) {}
