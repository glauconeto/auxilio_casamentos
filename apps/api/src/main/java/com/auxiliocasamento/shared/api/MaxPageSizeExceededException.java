package com.auxiliocasamento.shared.api;

import org.springframework.http.HttpStatus;

/**
 * {@code size} acima do máximo de {@link PageQuery#MAX_SIZE} → 400
 * {@code MAX_PAGE_SIZE_EXCEEDED}, sem truncamento silencioso (spec {@code api.md} §4).
 */
public class MaxPageSizeExceededException extends ApiException {

    public MaxPageSizeExceededException() {
        super(HttpStatus.BAD_REQUEST, "MAX_PAGE_SIZE_EXCEEDED",
                "O tamanho máximo de página é " + PageQuery.MAX_SIZE);
    }
}
