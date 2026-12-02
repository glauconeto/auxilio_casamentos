package com.auxiliocasamento.shared.api;

import org.springframework.http.HttpStatus;

/**
 * Exceção de domínio com contrato HTTP próprio: status e {@code code} do
 * envelope {@code {error:{code,message,details}}}.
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

    protected ApiException(HttpStatus status, String code, String message) {
        this(status, code, message, null);
    }

    protected ApiException(HttpStatus status, String code, String message, Throwable cause) {
        super(message, cause);
        this.status = status;
        this.code = code;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }
}
