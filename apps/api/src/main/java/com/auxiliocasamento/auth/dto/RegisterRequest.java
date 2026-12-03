package com.auxiliocasamento.auth.dto;

import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Requisição de criação de conta. Movido de {@code users/dto} para cá na
 * Etapa 3: registro é orquestrado pelo {@code auth} (spec {@code auth.md} §4).
 *
 * <p>{@code name} aparado <strong>antes</strong> da validação: o desserializador
 * corta os espaços das pontas e {@code @NotBlank}/{@code @Size} enxergam o
 * valor aparado (spec {@code users.md} §5, regra 7).
 */
public record RegisterRequest(
        @NotBlank @Email @Size(max = 255) String email,
        @NotBlank @Size(min = 2, max = 255)
        @JsonDeserialize(using = TrimmingStringDeserializer.class) String name,
        @NotBlank @Size(min = 8, max = 128) String password
) {
}
