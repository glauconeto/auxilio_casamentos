package com.auxiliocasamento.tasks.api;

import com.auxiliocasamento.shared.api.PageQuery;
import com.auxiliocasamento.shared.api.PageSort;
import com.auxiliocasamento.shared.dto.PageResponse;
import com.auxiliocasamento.shared.security.AuthenticatedUser;
import com.auxiliocasamento.tasks.application.TaskService;
import com.auxiliocasamento.tasks.domain.TaskPriority;
import com.auxiliocasamento.tasks.domain.TaskStatus;
import com.auxiliocasamento.tasks.dto.CreateTaskRequest;
import com.auxiliocasamento.tasks.dto.TaskMetricsResponse;
import com.auxiliocasamento.tasks.dto.TaskResponse;
import com.auxiliocasamento.tasks.dto.UpdateTaskRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Checklist de tarefas do evento (spec {@code tasks.md} §4). */
@Tag(name = "Tasks", description = "Tarefas do evento com responsável, prazo e prioridade")
@RestController
@RequestMapping("/api/v1/events/{eventId}/tasks")
public class TaskController {

    private final TaskService taskService;

    public TaskController(TaskService taskService) {
        this.taskService = taskService;
    }

    @Operation(summary = "Listar tarefas", description = "Paginado; sort aceita dueDate, priority e sortOrder")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Página de tarefas"),
        @ApiResponse(
                responseCode = "400",
                description = "Parâmetro inválido (MALFORMED_REQUEST ou MAX_PAGE_SIZE_EXCEEDED)"),
        @ApiResponse(responseCode = "401", description = "Token ausente ou inválido"),
        @ApiResponse(responseCode = "404", description = "Evento inexistente ou sem participação (EVENT_NOT_FOUND)")
    })
    @GetMapping
    public PageResponse<TaskResponse> list(
            @PathVariable UUID eventId,
            @Parameter(hidden = true)
                    @PageSort(
                            fields = {"dueDate", "priority", "sortOrder"},
                            defaultSort = "dueDate,asc")
                    PageQuery page,
            @RequestParam(required = false) TaskStatus status,
            @RequestParam(required = false) TaskPriority priority,
            @RequestParam(required = false) UUID assigneeId,
            @RequestParam(required = false) Boolean overdue) {
        return taskService.list(
                eventId, AuthenticatedUser.currentUserId(), status, priority, assigneeId, overdue, page);
    }

    @Operation(summary = "Criar tarefa", description = "Só membros do evento")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Tarefa criada"),
        @ApiResponse(responseCode = "401", description = "Token ausente ou inválido"),
        @ApiResponse(responseCode = "404", description = "Evento inexistente ou sem participação (EVENT_NOT_FOUND)"),
        @ApiResponse(responseCode = "422", description = "Dados inválidos ou responsável não membro")
    })
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TaskResponse create(@PathVariable UUID eventId, @Valid @RequestBody CreateTaskRequest request) {
        return taskService.create(eventId, AuthenticatedUser.currentUserId(), request);
    }

    @Operation(summary = "Detalhe da tarefa")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Tarefa"),
        @ApiResponse(responseCode = "401", description = "Token ausente ou inválido"),
        @ApiResponse(responseCode = "404", description = "Tarefa/evento não encontrado ou sem participação")
    })
    @GetMapping("/{taskId}")
    public TaskResponse get(@PathVariable UUID eventId, @PathVariable UUID taskId) {
        return taskService.get(eventId, taskId, AuthenticatedUser.currentUserId());
    }

    @Operation(
            summary = "Atualizar tarefa",
            description = "Atualização parcial; tarefa DONE só aceita reabrir (status)")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Tarefa atualizada"),
        @ApiResponse(responseCode = "401", description = "Token ausente ou inválido"),
        @ApiResponse(responseCode = "404", description = "Tarefa/evento não encontrado ou sem participação"),
        @ApiResponse(responseCode = "409", description = "Tarefa DONE imutável (TASK_DONE_IMMUTABLE)"),
        @ApiResponse(responseCode = "422", description = "Dados inválidos ou responsável não membro")
    })
    @PatchMapping("/{taskId}")
    public TaskResponse update(
            @PathVariable UUID eventId, @PathVariable UUID taskId, @Valid @RequestBody UpdateTaskRequest request) {
        return taskService.update(eventId, taskId, AuthenticatedUser.currentUserId(), request);
    }

    @Operation(summary = "Remover tarefa")
    @ApiResponses({
        @ApiResponse(responseCode = "204", description = "Tarefa removida"),
        @ApiResponse(responseCode = "401", description = "Token ausente ou inválido"),
        @ApiResponse(responseCode = "404", description = "Tarefa/evento não encontrado ou sem participação")
    })
    @DeleteMapping("/{taskId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID eventId, @PathVariable UUID taskId) {
        taskService.delete(eventId, taskId, AuthenticatedUser.currentUserId());
    }

    @Operation(summary = "Métricas de tarefas", description = "Contadores e as 5 próximas por prazo")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Métricas do evento"),
        @ApiResponse(responseCode = "401", description = "Token ausente ou inválido"),
        @ApiResponse(responseCode = "404", description = "Evento inexistente ou sem participação (EVENT_NOT_FOUND)")
    })
    @GetMapping("/metrics")
    public TaskMetricsResponse metrics(@PathVariable UUID eventId) {
        return taskService.metrics(eventId, AuthenticatedUser.currentUserId());
    }
}
