package com.auxiliocasamento.events.application;

import com.auxiliocasamento.events.api.TaskMetricsData;
import com.auxiliocasamento.events.api.TaskMetricsQuery;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Implementação temporária da porta de tarefas enquanto o módulo {@code tasks}
 * não existe (feature {@code events-dashboard}).
 */
@Component
public class ZeroTaskMetricsQuery implements TaskMetricsQuery {

    @Override
    public TaskMetricsData getMetrics(UUID eventId) {
        return new TaskMetricsData(0, 0, 0, 0, 0);
    }
}
