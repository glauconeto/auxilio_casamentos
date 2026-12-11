package com.auxiliocasamento.guests.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

/** Resposta de RSVP já registrada (spec {@code guests.md} §3). */
@Schema(description = "Resposta de RSVP do convidado")
public record RsvpResponse(boolean attending, int companionsCount, String notes, Instant respondedAt) {}
