package com.auxiliocasamento.tasks.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.auxiliocasamento.tasks.domain.Task;
import com.auxiliocasamento.tasks.domain.TaskPriority;
import com.auxiliocasamento.tasks.domain.TaskStatus;
import com.auxiliocasamento.tasks.dto.CreateTaskRequest;
import com.auxiliocasamento.tasks.dto.TaskMetricsResponse;
import com.auxiliocasamento.tasks.dto.TaskResponse;
import com.auxiliocasamento.tasks.dto.UpdateTaskRequest;
import com.auxiliocasamento.tasks.infrastructure.TaskRepository;
import com.auxiliocasamento.users.api.UserProfile;
import com.auxiliocasamento.users.api.UserPublicApi;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Regras do checklist isoladas (spec {@code tasks.md} §4 e §5). */
class TaskServiceTest {

    private static final UUID EVENT = UUID.randomUUID();
    private static final UUID USER = UUID.randomUUID();
    private static final UUID ASSIGNEE = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-12-14T12:00:00Z");

    private TaskRepository taskRepository;
    private TaskEventAccess access;
    private UserPublicApi userPublicApi;
    private TaskService service;

    @BeforeEach
    void setUp() {
        taskRepository = mock(TaskRepository.class);
        access = mock(TaskEventAccess.class);
        userPublicApi = mock(UserPublicApi.class);
        service = new TaskService(
                taskRepository, access, userPublicApi, Clock.fixed(NOW, ZoneOffset.UTC), "America/Sao_Paulo");
    }

    private Task task(TaskStatus status, LocalDate dueDate) {
        Task task = new Task(EVENT, "Reservar buffet", null, ASSIGNEE, dueDate, status, TaskPriority.HIGH, 0, USER);
        task.setId(UUID.randomUUID());
        task.setCreatedAt(OffsetDateTime.parse("2026-12-14T10:00:00Z"));
        return task;
    }

    @Test
    @Tag("tasks-core.AC-02")
    @Tag("tasks-core.AV-02")
    @DisplayName("criar tarefa grava e devolve a resposta com responsável")
    void create() {
        when(taskRepository.save(any(Task.class))).thenAnswer(invocation -> {
            Task saved = invocation.getArgument(0);
            saved.setId(UUID.randomUUID());
            saved.setCreatedAt(OffsetDateTime.parse("2026-12-14T10:00:00Z"));
            return saved;
        });
        when(access.isMember(EVENT, ASSIGNEE)).thenReturn(true);
        when(userPublicApi.findProfiles(List.of(ASSIGNEE)))
                .thenReturn(List.of(new UserProfile(ASSIGNEE, "Bia", "https://example.com/a.png")));

        TaskResponse response = service.create(
                EVENT,
                USER,
                new CreateTaskRequest(
                        "Reservar buffet",
                        "Ligar para o espaço",
                        ASSIGNEE,
                        LocalDate.of(2026, 12, 20),
                        TaskStatus.TODO,
                        TaskPriority.HIGH,
                        1));

        assertThat(response.title()).isEqualTo("Reservar buffet");
        assertThat(response.assignee().name()).isEqualTo("Bia");
        assertThat(response.status()).isEqualTo(TaskStatus.TODO);
        assertThat(response.overdue()).isFalse();
    }

    @Test
    @Tag("tasks-core.AC-02")
    @Tag("tasks-core.AV-02")
    @DisplayName("responsável que não é membro é recusado")
    void assigneeNotMember() {
        when(access.isMember(EVENT, ASSIGNEE)).thenReturn(false);

        assertThatThrownBy(() -> service.create(
                        EVENT,
                        USER,
                        new CreateTaskRequest("Tarefa", null, ASSIGNEE, null, TaskStatus.TODO, TaskPriority.MEDIUM, 0)))
                .isInstanceOf(AssigneeNotMemberException.class);
    }

    @Test
    @Tag("tasks-core.AC-04")
    @Tag("tasks-core.AV-04")
    @DisplayName("tarefa vencida é devolvida com overdue sem mudar o banco")
    void overdue() {
        Task late = task(TaskStatus.TODO, LocalDate.of(2026, 12, 10));
        when(taskRepository.findByEventIdAndId(EVENT, late.getId())).thenReturn(Optional.of(late));
        when(userPublicApi.findProfiles(List.of(ASSIGNEE))).thenReturn(List.of());

        TaskResponse response = service.get(EVENT, late.getId(), USER);

        assertThat(response.overdue()).isTrue();
        assertThat(late.getStatus()).isEqualTo(TaskStatus.TODO);
    }

    @Test
    @Tag("tasks-core.AC-05")
    @Tag("tasks-core.AV-05")
    @DisplayName("tarefa DONE só aceita reabrir; outros campos respondem 409")
    void doneIsImmutable() {
        Task done = task(TaskStatus.DONE, null);
        when(taskRepository.findByEventIdAndId(EVENT, done.getId())).thenReturn(Optional.of(done));

        assertThatThrownBy(() -> service.update(
                        EVENT,
                        done.getId(),
                        USER,
                        new UpdateTaskRequest("Novo título", null, null, null, null, null, null)))
                .isInstanceOf(TaskDoneImmutableException.class);
        assertThatThrownBy(() -> service.update(
                        EVENT, done.getId(), USER, new UpdateTaskRequest(null, null, null, null, null, null, 2)))
                .isInstanceOf(TaskDoneImmutableException.class);

        TaskResponse reopened = service.update(
                EVENT, done.getId(), USER, new UpdateTaskRequest(null, null, null, null, TaskStatus.TODO, null, null));
        assertThat(reopened.status()).isEqualTo(TaskStatus.TODO);
    }

    @Test
    @Tag("tasks-core.AC-05")
    @Tag("tasks-core.AV-05")
    @DisplayName("atualização parcial preserva campos ausentes")
    void updatePartial() {
        Task task = task(TaskStatus.TODO, LocalDate.of(2026, 12, 20));
        when(taskRepository.findByEventIdAndId(EVENT, task.getId())).thenReturn(Optional.of(task));

        TaskResponse response = service.update(
                EVENT, task.getId(), USER, new UpdateTaskRequest(null, "nova descrição", null, null, null, null, null));

        assertThat(response.description()).isEqualTo("nova descrição");
        assertThat(response.title()).isEqualTo("Reservar buffet");
        assertThat(response.priority()).isEqualTo(TaskPriority.HIGH);
    }

    @Test
    @Tag("tasks-core.AC-07")
    @Tag("tasks-core.AV-07")
    @DisplayName("métricas contam status, atraso e próximas tarefas")
    void metrics() {
        Task done = task(TaskStatus.DONE, null);
        Task inProgress = task(TaskStatus.IN_PROGRESS, LocalDate.of(2026, 12, 30));
        Task todoLate = task(TaskStatus.TODO, LocalDate.of(2026, 12, 10));
        Task cancelled = task(TaskStatus.CANCELLED, LocalDate.of(2026, 12, 10));
        Task next = task(TaskStatus.TODO, LocalDate.of(2026, 12, 20));
        when(taskRepository.findAllByEventId(EVENT)).thenReturn(List.of(done, inProgress, todoLate, cancelled, next));
        when(taskRepository.findTop5ByEventIdAndStatusNotInAndDueDateGreaterThanEqualOrderByDueDateAscIdAsc(
                        EVENT, List.of(TaskStatus.DONE, TaskStatus.CANCELLED), LocalDate.of(2026, 12, 14)))
                .thenReturn(List.of(next));
        when(userPublicApi.findProfiles(List.of(ASSIGNEE))).thenReturn(List.of());

        TaskMetricsResponse response = service.metrics(EVENT, USER);

        assertThat(response.total()).isEqualTo(5);
        assertThat(response.done()).isEqualTo(1);
        assertThat(response.inProgress()).isEqualTo(1);
        assertThat(response.todo()).isEqualTo(2);
        assertThat(response.overdue()).isEqualTo(1);
        assertThat(response.upcoming()).hasSize(1);
        assertThat(response.upcoming().get(0).title()).isEqualTo("Reservar buffet");
    }
}
