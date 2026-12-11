package com.auxiliocasamento.events.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** Alerta exibido no dashboard (spec {@code events.md} §3). */
@Schema(description = "Alerta com tipo e mensagem legível")
public record Alert(AlertType type, String message) {}
