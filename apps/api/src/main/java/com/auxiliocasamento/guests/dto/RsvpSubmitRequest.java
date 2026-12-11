package com.auxiliocasamento.guests.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Corpo público de submissão de RSVP (spec {@code guests.md} §3). */
@Schema(description = "Resposta de presença enviada pelo convidado")
public record RsvpSubmitRequest(
        @Schema(description = "O convidado comparecerá", example = "true") @NotNull
        Boolean attending,

        @Schema(description = "Quantidade de acompanhantes", example = "1") @Min(0)
        int companionsCount,

        @Schema(description = "Observações do convidado") @Size(max = 1000)
        String notes) {}
