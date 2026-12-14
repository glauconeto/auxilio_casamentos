package com.auxiliocasamento.events.api;

import java.util.List;
import java.util.UUID;

/** Porta das próximas tarefas para o dashboard (events.md §5). */
public interface UpcomingTasksQuery {

    List<UpcomingTaskData> getUpcoming(UUID eventId, int limit);
}
