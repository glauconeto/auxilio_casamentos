package com.auxiliocasamento.tasks.application;

import com.auxiliocasamento.events.EventPublicApi;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Autorização das rotas de tarefas: participação no evento (tasks.md §4 e §5). */
@Component
public class TaskEventAccess {

    private final EventPublicApi eventPublicApi;

    public TaskEventAccess(EventPublicApi eventPublicApi) {
        this.eventPublicApi = eventPublicApi;
    }

    public void requireMember(UUID eventId, UUID userId) {
        if (!isMember(eventId, userId)) {
            throw new EventAccessDeniedException();
        }
    }

    public boolean isMember(UUID eventId, UUID userId) {
        return eventPublicApi.isMember(eventId, userId);
    }
}
