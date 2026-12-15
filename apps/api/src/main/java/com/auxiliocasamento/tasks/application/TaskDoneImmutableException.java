package com.auxiliocasamento.tasks.application;

import com.auxiliocasamento.shared.api.ApiException;
import org.springframework.http.HttpStatus;

/** Tarefa DONE só pode ser reaberta (spec {@code tasks.md} §5, regra 4). */
public class TaskDoneImmutableException extends ApiException {

    public TaskDoneImmutableException() {
        super(
                HttpStatus.CONFLICT,
                "TASK_DONE_IMMUTABLE",
                "Tarefa concluída não pode ser alterada; reabra mudando o status");
    }
}
