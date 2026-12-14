package com.auxiliocasamento.guests.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

/** Link de RSVP devolvido ao casal (spec {@code guests.md} §4 e §5). */
@Schema(description = "Token público do convite e sua validade")
public record GuestInviteResponse(String token, Instant expiresAt) {}
