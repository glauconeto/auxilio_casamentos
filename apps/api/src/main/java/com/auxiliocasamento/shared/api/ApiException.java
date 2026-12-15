package com.auxiliocasamento.shared.api;

import java.util.Map;
import org.springframework.http.HttpStatus;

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
    private final Object details;

    protected ApiException(HttpStatus status, String code, String message) {
        this(status, code, message, null, Map.of(), null);
    }

    protected ApiException(HttpStatus status, String code, String message, Throwable cause) {
        this(status, code, message, cause, Map.of(), null);
    }

    protected ApiException(HttpStatus status, String code, String message, Map<String, String> headers) {
        this(status, code, message, null, headers, null);
    }

    /** Exceção de domínio que detalha o erro em {@code error.details} (spec {@code shared.md} §2). */
    protected ApiException(HttpStatus status, String code, String message, Object details) {
        this(status, code, message, null, Map.of(), details);
    }

    private ApiException(
            HttpStatus status,
            String code,
            String message,
            Throwable cause,
            Map<String, String> headers,
            Object details) {
        super(message, cause);
        this.status = status;
        this.code = code;
        this.headers = headers == null ? Map.of() : Map.copyOf(headers);
        this.details = details;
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

    /** Detalhes estruturados opcionais para {@code error.details}. */
    public Object getDetails() {
        return details;
    }
}
