package com.auxiliocasamento.shared.api;

import org.springframework.http.HttpStatus;

import java.util.Map;

/**
 * Exceção de domínio com contrato HTTP próprio: status, {@code code} do
 * envelope {@code {error:{code,message,details}}} e headers opcionais de
 * resposta (ex.: {@code Retry-After} em 429 — spec {@code api.md} §8).
 *
 * <p>É a ponte que permite ao {@link GlobalExceptionHandler} mapear exceções de
 * qualquer módulo <strong>sem que o módulo {@code shared} dependa de módulos de
 * negócio</strong> (ver spec {@code shared.md} §2): cada exceção de domínio estende
 * esta classe e o advice a trata genericamente.
 *
 * <p>Convenção: a mensagem exposta é segura (sem PII, sem detalhar qual campo
 * falhou em autenticação — ver spec {@code auth.md} §6.8).
 */
public abstract class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String code;
    private final Map<String, String> headers;

    protected ApiException(HttpStatus status, String code, String message) {
        this(status, code, message, null, Map.of());
    }

    protected ApiException(HttpStatus status, String code, String message, Throwable cause) {
        this(status, code, message, cause, Map.of());
    }

    protected ApiException(HttpStatus status, String code, String message, Map<String, String> headers) {
        this(status, code, message, null, headers);
    }

    private ApiException(HttpStatus status, String code, String message,
                         Throwable cause, Map<String, String> headers) {
        super(message, cause);
        this.status = status;
        this.code = code;
        this.headers = headers == null ? Map.of() : Map.copyOf(headers);
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }

    /** Headers HTTP adicionais na resposta (vazio por padrão). */
    public Map<String, String> getHeaders() {
        return headers;
    }
}
