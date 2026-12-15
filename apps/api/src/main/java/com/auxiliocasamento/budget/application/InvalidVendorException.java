package com.auxiliocasamento.budget.application;

import com.auxiliocasamento.shared.api.ApiException;
import org.springframework.http.HttpStatus;

/** {@code vendorId} que não existe ou pertence a outro evento (spec {@code budget.md} §5, regra 7). */
public class InvalidVendorException extends ApiException {

    public InvalidVendorException() {
        super(HttpStatus.UNPROCESSABLE_ENTITY, "VALIDATION_ERROR", "Fornecedor inválido para o evento");
    }
}
