package com.auxiliocasamento.guests.dto;

import com.auxiliocasamento.guests.domain.InviteStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

/** Convidado devolvido pela API (spec {@code guests.md} §3). */
@Schema(description = "Convidado do evento")
public record GuestResponse(
        UUID id,
        String name,
        String email,
        String phone,
        GuestGroupResponse group,
        int companionsAllowed,
        String dietaryRestrictions,
        String notes,
        InviteStatus inviteStatus,
        RsvpResponse rsvp,
        Instant createdAt) {}
