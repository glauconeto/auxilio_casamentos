package com.auxiliocasamento.guests.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

/** Grupo/família de convidados na resposta de um convidado (spec guests.md §3). */
@Schema(description = "Grupo de convidados")
public record GuestGroupResponse(UUID id, String name) {}
