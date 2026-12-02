package com.auxiliocasamento.shared.dto;

/**
 * Envelope padrão de erro da API (spec {@code api.md} §3 e {@code shared.md} §2).
 *
 * <pre>{@code
 * {
 *   "error": { "code": "VALIDATION_ERROR", "message": "Requisição inválida", "details": null }
 * }
 * }</pre>
 */
public record ErrorResponse(ErrorDetail error) {

    public static ErrorResponse of(String code, String message) {
        return new ErrorResponse(new ErrorDetail(code, message, null));
    }

    public static ErrorResponse of(String code, String message, Object details) {
        return new ErrorResponse(new ErrorDetail(code, message, details));
    }
}
