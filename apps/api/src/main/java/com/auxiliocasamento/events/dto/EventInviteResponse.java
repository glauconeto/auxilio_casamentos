package com.auxiliocasamento.events.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

/** Convite gerado (spec {@code events.md} §3): o token só aparece nesta resposta. */
public record EventInviteResponse(
        @Schema(description = "Token opaco do link de convite (43 caracteres base64url)")
        String token,

        Instant expiresAt) {}
