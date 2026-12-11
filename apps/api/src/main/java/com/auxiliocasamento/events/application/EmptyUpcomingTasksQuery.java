package com.auxiliocasamento.events.application;

import com.auxiliocasamento.events.api.UpcomingTaskData;
import com.auxiliocasamento.events.api.UpcomingTasksQuery;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Implementação temporária da porta de tarefas enquanto o módulo {@code tasks}
 * não existe (feature {@code events-dashboard}).
 */
@Component
public class EmptyUpcomingTasksQuery implements UpcomingTasksQuery {

    @Override
    public List<UpcomingTaskData> getUpcoming(UUID eventId, int limit) {
        return List.of();
    }
}
