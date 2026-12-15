# Spec — Módulo `tasks`

> Pacote: `com.auxiliocasamento.tasks`
> Responsabilidade: checklist de tarefas do evento com atribuição, prazos e prioridades.

---

## 1. Responsabilidades

- CRUD de tarefas por evento.
- Atribuição de responsável (membro do evento).
- Controle de status e prioridade.
- Métricas de tarefas para o dashboard (próximas, atrasadas).

---

## 2. Modelo de dados

O módulo é dono da tabela `tasks`.

### Tabela (rascunho)

```sql
CREATE TABLE tasks (
    id              UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    event_id        UUID NOT NULL REFERENCES events(id) ON DELETE CASCADE,
    title           VARCHAR(255) NOT NULL,
    description     TEXT,
    assignee_id     UUID REFERENCES users(id) ON DELETE SET NULL,
    due_date        DATE,
    status          VARCHAR(20) NOT NULL DEFAULT 'TODO',    -- TODO | IN_PROGRESS | DONE | CANCELLED
    priority        VARCHAR(20) NOT NULL DEFAULT 'MEDIUM',  -- LOW | MEDIUM | HIGH | URGENT
    sort_order      INT NOT NULL DEFAULT 0,
    created_by      UUID REFERENCES users(id) ON DELETE SET NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_tasks_event ON tasks(event_id);
CREATE INDEX idx_tasks_assignee ON tasks(assignee_id);
CREATE INDEX idx_tasks_due_date ON tasks(due_date) WHERE status NOT IN ('DONE', 'CANCELLED');
```

### Efeitos de exclusão

- Excluir o evento apaga suas tarefas (cascata no banco).
- Excluir a conta de um usuário mantém as tarefas, com `assignee_id` e `created_by` nulos onde apontavam para ele (FK `SET NULL`).
- O módulo **não consome** `EventDeletedEvent` nem `UserDeletedEvent`: não há efeito externo ao banco a tratar.

### Status (`TaskStatus`)
- `TODO` — a fazer
- `IN_PROGRESS` — em andamento
- `DONE` — concluída
- `CANCELLED` — cancelada

### Prioridade (`TaskPriority`)
- `LOW`, `MEDIUM`, `HIGH`, `URGENT`

---

## 3. DTOs

### `CreateTaskRequest`
```java
record CreateTaskRequest(
    @NotBlank @Size(max = 255) String title,
    @Size(max = 2000) String description,
    UUID assigneeId,
    LocalDate dueDate,
    @NotNull TaskStatus status,
    @NotNull TaskPriority priority,
    int sortOrder
) {}
```

### `UpdateTaskRequest`
```java
record UpdateTaskRequest(
    @Size(max = 255) String title,
    @Size(max = 2000) String description,
    UUID assigneeId,
    LocalDate dueDate,
    TaskStatus status,
    TaskPriority priority,
    Integer sortOrder
) {}
```

### `TaskResponse`
```java
record TaskResponse(
    UUID id,
    String title,
    String description,
    AssigneeSummary assignee,    // { id, name, avatarUrl } ou null
    LocalDate dueDate,
    boolean overdue,             // dueDate < today && status != DONE/CANCELLED
    TaskStatus status,
    TaskPriority priority,
    int sortOrder,
    Instant createdAt
) {}
```

### `TaskMetricsResponse` (dashboard)
```java
record TaskMetricsResponse(
    int total,
    int done,
    int inProgress,
    int todo,
    int overdue,
    List<UpcomingTaskSummary> upcoming   // próximas 5 por due_date
) {}

// AssigneeSummary: { id, name, avatarUrl }
record AssigneeSummary(UUID id, String name, String avatarUrl) {}

record UpcomingTaskSummary(
    UUID id, String title, LocalDate dueDate, AssigneeSummary assignee
) {}
```

---

## 4. Endpoints

Base: `/api/v1`

| Método | Path | Acesso | Descrição |
|--------|------|-------------|-----------|
| `GET`    | `/events/:id/tasks` | membro | Lista tarefas com filtros (paginado) |
| `POST`   | `/events/:id/tasks` | membro | Cria tarefa |
| `GET`    | `/events/:id/tasks/:taskId` | membro | Detalhe da tarefa |
| `PATCH`  | `/events/:id/tasks/:taskId` | membro | Atualiza tarefa |
| `DELETE` | `/events/:id/tasks/:taskId` | membro | Remove tarefa |
| `GET`    | `/events/:id/tasks/metrics` | membro | Métricas |

> Membro do evento é quem tem participação em `event_members` (`events.md` §5); todo membro tem o mesmo acesso às tarefas.

#### Parâmetros de filtro em `GET /events/:id/tasks`
Paginação conforme `api.md` §4.

```
?status=TODO|IN_PROGRESS|DONE|CANCELLED
&priority=LOW|MEDIUM|HIGH|URGENT
&assigneeId=
&overdue=true
&sort=dueDate,asc | priority,desc | sortOrder,asc
```

A ordenação padrão é `dueDate,asc`, com desempate por `id`.

---

## 5. Regras de negócio

1. `assigneeId` deve ser um membro do evento (participação em `event_members`). Validado via `EventPublicApi.isMember()`.
2. **Overdue**: tarefa com `due_date < today` e `status` ≠ `DONE`/`CANCELLED`. Calculado no service, não persistido.
3. Todo membro do evento altera qualquer campo de qualquer tarefa do evento.
4. Tarefa `DONE` só aceita `PATCH` que altere `status` para `TODO`, `IN_PROGRESS` ou `CANCELLED` (reabrir); qualquer outra alteração responde 409 `TASK_DONE_IMMUTABLE` e nada muda.
5. Ao deletar uma tarefa, não há cascata (tarefa é de registro; não vincula outros dados).
6. `created_by` é preenchido automaticamente com o `userId` autenticado.

---

## 6. API pública (inter-módulo)

```java
// com.auxiliocasamento.tasks.TaskPublicApi
public interface TaskPublicApi {
    TaskMetricsData getMetrics(UUID eventId);
    List<UpcomingTaskData> getUpcoming(UUID eventId, int limit);
}
```

É a API do próprio módulo. Para o dashboard, o `tasks` implementa as portas `TaskMetricsQuery` e `UpcomingTasksQuery`, declaradas pelo `events` em `events.api` (feature `events-dashboard`), evitando que o `events` dependa do `tasks`.

---

## 7. Estrutura de pacotes

```
com.auxiliocasamento.tasks/
  api/
    TaskController.java
  application/
    TaskService.java
  domain/
    Task.java
    TaskStatus.java     # enum
    TaskPriority.java   # enum
  infrastructure/
    TaskRepository.java
  dto/
    CreateTaskRequest.java
    UpdateTaskRequest.java
    TaskResponse.java
    TaskMetricsResponse.java
    UpcomingTaskSummary.java
    AssigneeSummary.java
```

---

## 8. Exceções de domínio

| Classe | Situação | HTTP |
|--------|----------|------|
| `TaskNotFoundException` | Tarefa não encontrada | 404 |
| `AssigneeNotMemberException` | Responsável não é membro do evento (`VALIDATION_ERROR`) | 422 |
| `TaskDoneImmutableException` | Alteração indevida de tarefa `DONE` (`TASK_DONE_IMMUTABLE`) | 409 |

---

## 9. Testes esperados

| Tipo | Cobertura mínima |
|------|-----------------|
| `TaskServiceTest` | CRUD, cálculo de overdue, regra de collaborator |
| `TaskControllerIT` | Contrato HTTP + autorização por participação no evento |
| Módulo | `ApplicationModules.verify()` |
