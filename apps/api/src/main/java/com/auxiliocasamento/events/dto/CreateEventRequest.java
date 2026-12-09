package com.auxiliocasamento.events.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/**
 * Corpo do {@code POST /api/v1/events} (spec {@code events.md} §3).
 *
 * <p>{@code title} chega sem os espaços das pontas: o construtor canônico, usado
 * pelo Jackson, apara antes da validação.
 */
public record CreateEventRequest(
        @Schema(description = "Título do evento", example = "Casamento Ana e Bia") @NotBlank @Size(max = 255)
        String title,

        @Schema(description = "Descrição livre", example = "Cerimônia e festa no sítio") @Size(max = 1000)
        String description,

        @Schema(description = "Data do casamento (AAAA-MM-DD)", example = "2027-06-14")
        LocalDate weddingDate) {

    public CreateEventRequest {
        title = title == null ? null : title.strip();
    }
}
