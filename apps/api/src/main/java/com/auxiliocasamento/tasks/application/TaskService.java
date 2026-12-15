package com.auxiliocasamento.tasks.application;

import com.auxiliocasamento.shared.api.PageQuery;
import com.auxiliocasamento.shared.dto.PageResponse;
import com.auxiliocasamento.tasks.domain.Task;
import com.auxiliocasamento.tasks.domain.TaskPriority;
import com.auxiliocasamento.tasks.domain.TaskStatus;
import com.auxiliocasamento.tasks.dto.AssigneeSummary;
import com.auxiliocasamento.tasks.dto.CreateTaskRequest;
import com.auxiliocasamento.tasks.dto.TaskMetricsResponse;
import com.auxiliocasamento.tasks.dto.TaskResponse;
import com.auxiliocasamento.tasks.dto.UpcomingTaskSummary;
import com.auxiliocasamento.tasks.dto.UpdateTaskRequest;
import com.auxiliocasamento.tasks.infrastructure.TaskRepository;
import com.auxiliocasamento.users.api.UserProfile;
import com.auxiliocasamento.users.api.UserPublicApi;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Regras do checklist de tarefas (spec {@code tasks.md} §4 e §5). */
@Service
public class TaskService {

    private final TaskRepository taskRepository;
    private final TaskEventAccess access;
    private final UserPublicApi userPublicApi;
    private final Clock clock;
    private final ZoneId zone;

    public TaskService(
            TaskRepository taskRepository,
            TaskEventAccess access,
            UserPublicApi userPublicApi,
            Clock clock,
            @Value("${app.events.time-zone:America/Sao_Paulo}") String timeZone) {
        this.taskRepository = taskRepository;
        this.access = access;
        this.userPublicApi = userPublicApi;
        this.clock = clock;
        this.zone = ZoneId.of(timeZone);
    }

    @Transactional
    public TaskResponse create(UUID eventId, UUID userId, CreateTaskRequest request) {
        access.requireMember(eventId, userId);
        requireAssigneeMember(eventId, request.assigneeId());
        Task task = taskRepository.save(new Task(
                eventId,
                request.title().strip(),
                request.description(),
                request.assigneeId(),
                request.dueDate(),
                request.status(),
                request.priority(),
                request.sortOrder(),
                userId));
        return toResponse(task);
    }

    @Transactional(readOnly = true)
    public PageResponse<TaskResponse> list(
            UUID eventId,
            UUID userId,
            TaskStatus status,
            TaskPriority priority,
            UUID assigneeId,
            Boolean overdue,
            PageQuery page) {
        access.requireMember(eventId, userId);
        LocalDate today = today();
        return PageResponse.of(taskRepository
                .search(eventId, status, priority, assigneeId, overdue, today, page.toPageable())
                .map(task -> toResponse(task, today)));
    }

    @Transactional(readOnly = true)
    public TaskResponse get(UUID eventId, UUID taskId, UUID userId) {
        access.requireMember(eventId, userId);
        return toResponse(requireTask(eventId, taskId), today());
    }

    @Transactional
    public TaskResponse update(UUID eventId, UUID taskId, UUID userId, UpdateTaskRequest request) {
        access.requireMember(eventId, userId);
        Task task = requireTask(eventId, taskId);
        validateReopen(task, request);
        if (request.title() != null) {
            task.setTitle(request.title().strip());
        }
        if (request.description() != null) {
            task.setDescription(request.description());
        }
        if (request.assigneeId() != null) {
            requireAssigneeMember(eventId, request.assigneeId());
            task.setAssigneeId(request.assigneeId());
        }
        if (request.dueDate() != null) {
            task.setDueDate(request.dueDate());
        }
        if (request.status() != null) {
            task.setStatus(request.status());
        }
        if (request.priority() != null) {
            task.setPriority(request.priority());
        }
        if (request.sortOrder() != null) {
            task.setSortOrder(request.sortOrder());
        }
        return toResponse(task, today());
    }

    @Transactional
    public void delete(UUID eventId, UUID taskId, UUID userId) {
        access.requireMember(eventId, userId);
        taskRepository.delete(requireTask(eventId, taskId));
    }

    @Transactional(readOnly = true)
    public TaskMetricsResponse metrics(UUID eventId, UUID userId) {
        access.requireMember(eventId, userId);
        return metricsForEvent(eventId);
    }

    /** Métricas sem usuário: usadas pela porta do dashboard ({@code events.api}). */
    @Transactional(readOnly = true)
    public TaskMetricsResponse metricsForEvent(UUID eventId) {
        LocalDate today = today();
        List<Task> tasks = taskRepository.findAllByEventId(eventId);
        int done = 0;
        int inProgress = 0;
        int todo = 0;
        int overdue = 0;
        for (Task task : tasks) {
            switch (task.getStatus()) {
                case DONE -> done++;
                case IN_PROGRESS -> inProgress++;
                case TODO -> todo++;
                case CANCELLED -> {
                    // não conta em nenhum contador de progresso
                }
            }
            if (isOverdue(task, today)) {
                overdue++;
            }
        }
        return new TaskMetricsResponse(tasks.size(), done, inProgress, todo, overdue, upcoming(eventId, 5));
    }

    /** Próximas tarefas por prazo, para a porta do dashboard. */
    @Transactional(readOnly = true)
    public List<UpcomingTaskSummary> upcoming(UUID eventId, int limit) {
        List<Task> upcoming = taskRepository
                .findByEventIdAndStatusNotInAndDueDateGreaterThanEqualOrderByDueDateAscIdAsc(
                        eventId, List.of(TaskStatus.DONE, TaskStatus.CANCELLED), today())
                .stream()
                .limit(Math.max(0, limit))
                .toList();
        Map<UUID, UserProfile> profiles = profilesOf(upcoming);
        return upcoming.stream().map(task -> toSummary(task, profiles)).toList();
    }

    /** Tarefa DONE só aceita reabrir; qualquer outra alteração é imutável (regra 4). */
    private void validateReopen(Task task, UpdateTaskRequest request) {
        if (task.getStatus() != TaskStatus.DONE) {
            return;
        }
        boolean reopening = request.status() != null && request.status() != TaskStatus.DONE;
        boolean otherChange = request.title() != null
                || request.description() != null
                || request.assigneeId() != null
                || request.dueDate() != null
                || request.priority() != null
                || request.sortOrder() != null;
        if (!reopening || otherChange) {
            throw new TaskDoneImmutableException();
        }
    }

    private void requireAssigneeMember(UUID eventId, UUID assigneeId) {
        if (assigneeId != null && !access.isMember(eventId, assigneeId)) {
            throw new AssigneeNotMemberException();
        }
    }

    private Task requireTask(UUID eventId, UUID taskId) {
        return taskRepository.findByEventIdAndId(eventId, taskId).orElseThrow(TaskNotFoundException::new);
    }

    private TaskResponse toResponse(Task task, LocalDate today) {
        return new TaskResponse(
                task.getId(),
                task.getTitle(),
                task.getDescription(),
                assignee(task.getAssigneeId()),
                task.getDueDate(),
                isOverdue(task, today),
                task.getStatus(),
                task.getPriority(),
                task.getSortOrder(),
                task.getCreatedAt() == null ? null : task.getCreatedAt().toInstant());
    }

    private TaskResponse toResponse(Task task) {
        return toResponse(task, today());
    }

    private UpcomingTaskSummary toSummary(Task task, Map<UUID, UserProfile> profiles) {
        UserProfile profile = task.getAssigneeId() == null ? null : profiles.get(task.getAssigneeId());
        return new UpcomingTaskSummary(
                task.getId(),
                task.getTitle(),
                task.getDueDate(),
                profile == null ? null : new AssigneeSummary(profile.id(), profile.name(), profile.avatarUrl()));
    }

    private AssigneeSummary assignee(UUID assigneeId) {
        if (assigneeId == null) {
            return null;
        }
        return userPublicApi.findProfiles(List.of(assigneeId)).stream()
                .findFirst()
                .map(profile -> new AssigneeSummary(profile.id(), profile.name(), profile.avatarUrl()))
                .orElse(null);
    }

    private Map<UUID, UserProfile> profilesOf(List<Task> tasks) {
        List<UUID> ids = tasks.stream()
                .map(Task::getAssigneeId)
                .filter(java.util.Objects::nonNull)
                .distinct()
                .toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        return userPublicApi.findProfiles(ids).stream()
                .collect(Collectors.toMap(UserProfile::id, Function.identity(), (a, b) -> a));
    }

    private boolean isOverdue(Task task, LocalDate today) {
        return task.getDueDate() != null
                && task.getDueDate().isBefore(today)
                && task.getStatus() != TaskStatus.DONE
                && task.getStatus() != TaskStatus.CANCELLED;
    }

    private LocalDate today() {
        return LocalDate.now(clock.withZone(zone));
    }
}
