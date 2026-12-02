package com.auxiliocasamento.shared.dto;

/**
 * Detalhe de um erro — ver {@link ErrorResponse}.
 *
 * @param code    código em SNAKE_UPPER_CASE (ex.: VALIDATION_ERROR)
 * @param message mensagem legível ao humano
 */
public record ErrorDetail(String code, String message, Object details) {
}
