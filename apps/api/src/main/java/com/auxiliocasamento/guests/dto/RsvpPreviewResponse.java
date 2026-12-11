package com.auxiliocasamento.guests.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;

/** Dados mínimos para exibir o formulário público de RSVP (spec {@code guests.md} §4). */
@Schema(description = "Prévia pública do convite para o formulário de RSVP")
public record RsvpPreviewResponse(String guestName, int companionsAllowed, LocalDate weddingDate) {}
