package com.auxiliocasamento.guests.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/** Corpo de `POST /events/{eventId}/guests` (spec {@code guests.md} §3). */
@Schema(description = "Dados para cadastrar um convidado")
public record CreateGuestRequest(
        @Schema(description = "Nome completo", example = "Ana Maria Silva") @NotBlank @Size(max = 255)
        String name,

        @Schema(description = "E-mail do convidado", example = "ana@example.com") @Email @Size(max = 255)
        String email,

        @Schema(description = "Telefone", example = "+55 11 99999-9999") @Size(max = 30)
        String phone,

        @Schema(description = "ID do grupo/família") UUID groupId,

        @Schema(description = "Acompanhantes permitidos", example = "2") @Min(0) @Max(10)
        int companionsAllowed,

        @Schema(description = "Restrições alimentares") @Size(max = 500)
        String dietaryRestrictions,

        @Schema(description = "Observações") @Size(max = 1000)
        String notes) {}
