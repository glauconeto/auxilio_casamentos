package com.auxiliocasamento.shared.dto;

import java.util.List;
import org.springframework.data.domain.Page;

/**
 * Envelope de listagem paginada {@code {data, meta}} (spec {@code api.md} §3 e
 * §4; {@code shared.md} §3).
 */
public record PageResponse<T>(List<T> data, PageMeta meta) {

    public static <T> PageResponse<T> of(Page<T> page) {
        return new PageResponse<>(
                page.getContent(),
                new PageMeta(
                        page.getNumber(),
                        page.getSize(),
                        page.getTotalElements(),
                        page.getTotalPages(),
                        page.hasNext(),
                        page.hasPrevious()));
    }
}
