package com.auxiliocasamento.guests.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/**
 * Corpo de `PATCH /guests/{guestId}` (spec {@code guests.md} §3).
 *
 * <p>Campo ausente ou {@code null} preserva o valor atual; apenas valores não
 * nulos são aplicados.
 */
@Schema(description = "Atualização parcial de um convidado")
@ValidGuestUpdate
public record UpdateGuestRequest(
        @Schema(description = "Nome completo") @Size(max = 255)
        String name,

        @Schema(description = "E-mail do convidado") @Email @Size(max = 255)
        String email,

        @Schema(description = "Telefone") @Size(max = 30) String phone,
        @Schema(description = "ID do grupo/família") UUID groupId,

        @Schema(description = "Acompanhantes permitidos") @Min(0) @Max(10)
        Integer companionsAllowed,

        @Schema(description = "Restrições alimentares") String dietaryRestrictions,
        @Schema(description = "Observações") String notes) {}
