package com.auxiliocasamento.events.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** Contadores de convidados no dashboard (spec {@code events.md} §3). */
@Schema(description = "Contagem de convidados do evento")
public record GuestMetrics(int total, int confirmed, int pending, int declined) {}
