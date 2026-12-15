package com.auxiliocasamento.tasks.application;

import com.auxiliocasamento.shared.api.ApiException;
import org.springframework.http.HttpStatus;

/** Tarefa inexistente ou de outro evento (spec {@code tasks.md} §8). */
public class TaskNotFoundException extends ApiException {

    public TaskNotFoundException() {
        super(HttpStatus.NOT_FOUND, "NOT_FOUND", "Tarefa não encontrada");
    }
}
