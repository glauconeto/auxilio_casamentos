package com.auxiliocasamento.tasks.application;

import com.auxiliocasamento.events.api.TaskMetricsData;
import com.auxiliocasamento.events.api.TaskMetricsQuery;
import com.auxiliocasamento.events.api.UpcomingTaskData;
import com.auxiliocasamento.events.api.UpcomingTasksQuery;
import com.auxiliocasamento.tasks.dto.TaskMetricsResponse;
import com.auxiliocasamento.tasks.dto.UpcomingTaskSummary;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Implementa as portas de tarefas do dashboard, declaradas pelo {@code events}
 * (feature {@code tasks-dashboard}; {@code tasks.md} §6), mantendo o {@code events}
 * sem depender do {@code tasks}.
 */
@Component
public class TaskDashboardAdapter implements TaskMetricsQuery, UpcomingTasksQuery {

    private final TaskService taskService;

    public TaskDashboardAdapter(TaskService taskService) {
        this.taskService = taskService;
    }

    @Override
    public TaskMetricsData getMetrics(UUID eventId) {
        TaskMetricsResponse response = taskService.metricsForEvent(eventId);
        return new TaskMetricsData(
                response.total(), response.done(), response.inProgress(), response.todo(), response.overdue());
    }

    @Override
    public List<UpcomingTaskData> getUpcoming(UUID eventId, int limit) {
        return taskService.upcoming(eventId, limit).stream()
                .map(TaskDashboardAdapter::toData)
                .toList();
    }

    private static UpcomingTaskData toData(UpcomingTaskSummary summary) {
        return new UpcomingTaskData(
                summary.id(),
                summary.title(),
                summary.dueDate(),
                summary.assignee() == null ? null : summary.assignee().name());
    }
}
