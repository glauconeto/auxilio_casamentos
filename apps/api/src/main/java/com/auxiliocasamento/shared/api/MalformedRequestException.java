package com.auxiliocasamento.shared.api;

import org.springframework.http.HttpStatus;

/**
 * Parâmetro de requisição inválido que não é erro de validação de corpo →
 * 400 {@code MALFORMED_REQUEST} (spec {@code api.md} §4; ex.: {@code page}
 * negativo, {@code sort} com campo desconhecido).
 */
public class MalformedRequestException extends ApiException {

    public MalformedRequestException(String message) {
        super(HttpStatus.BAD_REQUEST, "MALFORMED_REQUEST", message);
    }
}
