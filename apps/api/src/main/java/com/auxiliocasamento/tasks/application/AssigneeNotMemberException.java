package com.auxiliocasamento.tasks.application;

import com.auxiliocasamento.shared.api.ApiException;
import org.springframework.http.HttpStatus;

/** Responsável que não participa do evento (spec {@code tasks.md} §5 e §8). */
public class AssigneeNotMemberException extends ApiException {

    public AssigneeNotMemberException() {
        super(HttpStatus.UNPROCESSABLE_ENTITY, "VALIDATION_ERROR", "Responsável não é membro do evento");
    }
}
