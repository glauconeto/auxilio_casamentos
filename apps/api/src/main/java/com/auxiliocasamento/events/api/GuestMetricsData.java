package com.auxiliocasamento.events.api;

/** Métricas de convidados devolvidas pela porta do dashboard (events.md §3). */
public record GuestMetricsData(int total, int confirmed, int declined, int pending) {}
