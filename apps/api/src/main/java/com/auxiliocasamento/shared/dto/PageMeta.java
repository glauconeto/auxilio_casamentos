package com.auxiliocasamento.shared.dto;

/**
 * Campo {@code meta} do envelope paginado (spec {@code api.md} §3).
 */
public record PageMeta(
        int page,
        int size,
        long total,
        int totalPages,
        boolean hasNext,
        boolean hasPrevious) {
}
