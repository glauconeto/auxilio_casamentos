package com.auxiliocasamento.guests;

/**
 * Métricas de convidados expostas ao módulo {@code events} (spec {@code guests.md} §6).
 *
 * <p>Tipo do pacote raiz: é a API pública do módulo, sem expor entidades.
 */
public record GuestMetricsData(int total, int confirmed, int declined, int pending, int totalSeats) {}
