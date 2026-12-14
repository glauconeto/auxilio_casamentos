package com.auxiliocasamento.guests.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Corpo de criação/renomeação de grupo (spec {@code guests.md} §4). */
@Schema(description = "Nome do grupo de convidados")
public record GuestGroupRequest(
        @Schema(example = "Família Noiva") @NotBlank @Size(max = 100)
        String name) {}
