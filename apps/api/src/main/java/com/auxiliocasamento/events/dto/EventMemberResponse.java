package com.auxiliocasamento.events.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

/** Membro do evento, sem e-mail (spec {@code events.md} §3). */
public record EventMemberResponse(
        UUID userId,
        String name,
        @Schema(description = "null quando não há avatar") String avatarUrl,

        @Schema(description = "true só para o titular do evento")
        boolean owner,

        Instant joinedAt) {}
