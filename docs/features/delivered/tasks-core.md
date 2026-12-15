# Feature: Núcleo de tarefas

> Estado: entregue em 2026-12-14
> Tipo: feature
> Módulos: tasks, events, users

## Problema e escopo

O casal precisa do checklist do casamento: tarefas com responsável, prazo e prioridade. Esta fatia entrega o CRUD, a listagem com filtros, as métricas e o cálculo de atraso. A integração com o dashboard (portas `TaskMetricsQuery`/`UpcomingTasksQuery`) fica para a fatia seguinte.

### Incluído

- Migração da tabela `tasks` com índices e defaults `TODO`/`MEDIUM`.
- CRUD de tarefas em `/events/{id}/tasks`, com autorização por membro via `EventPublicApi`.
- Listagem paginada com filtros `status`, `priority`, `assigneeId`, `overdue` e `sort`.
- Cálculo de `overdue` em tempo real e regra de tarefa `DONE` imutável (409).
- `GET /events/{id}/tasks/metrics` com contadores e as próximas 5 tarefas.
- Nome/avatar do responsável via `UserPublicApi`; DTOs, OpenAPI e testes com tags.

### Fora

- Implementação das portas `TaskMetricsQuery` e `UpcomingTasksQuery` e remoção dos fallbacks do `events` (fatia `tasks-dashboard`).
- Edição de tarefa `DONE` por rotina; aqui só a reabertura por `status`.
- Notificações de tarefas atrasadas.

## Referências

- Spec: [tasks.md](../../specs/tasks.md) §1 a §9; [events.md](../../specs/events.md) §6 e §9; [users.md](../../specs/users.md) §11; [api.md](../../specs/api.md) §3, §4, §5, §6 e §12
- ADR: nenhum

## Critérios de aceite

- **AC-01** — A migração cria `tasks` com `event_id` em `ON DELETE CASCADE`, `assignee_id`/`created_by` em `ON DELETE SET NULL`, default `status='TODO'` e `priority='MEDIUM'`, e índices por evento, responsável e `due_date` parcial.
- **AC-02** — `POST /api/v1/events/{eventId}/tasks` por membro responde 201 com `TaskResponse`; `title` em branco/acima de 255, `status` ou `priority` nulos e `assigneeId` que não é membro do evento respondem 422, sem gravar.
- **AC-03** — `GET /api/v1/events/{eventId}/tasks` por membro responde 200 com envelope paginado e os filtros `status`, `priority`, `assigneeId` e `overdue`; `sort` aceita `dueDate`, `priority` e `sortOrder`, padrão `dueDate,asc` com desempate por `id`; `size>100` e `sort` inválido respondem 400.
- **AC-04** — `GET /api/v1/events/{eventId}/tasks/{taskId}` responde 200; tarefa com `due_date` anterior a hoje e `status` diferente de `DONE`/`CANCELLED` é devolvida com `overdue=true` sem alterar o banco; tarefa de outro evento responde 404 `NOT_FOUND`.
- **AC-05** — `PATCH` por membro atualiza os campos enviados (ausente ou `null` preserva), respondendo 200; em tarefa `DONE`, só a mudança de `status` para `TODO`, `IN_PROGRESS` ou `CANCELLED` é aceita, e qualquer outra alteração responde 409 `TASK_DONE_IMMUTABLE` sem mudar nada.
- **AC-06** — `DELETE /api/v1/events/{eventId}/tasks/{taskId}` por membro responde 204; de outro evento, 404 `NOT_FOUND`.
- **AC-07** — `GET /api/v1/events/{eventId}/tasks/metrics` por membro responde 200 com `total`, `done`, `inProgress`, `todo`, `overdue` e as 5 próximas tarefas por `dueDate` (sem `DONE`/`CANCELLED`), cada uma com responsável.
- **AC-08** — Todas as rotas respondem 401 sem Bearer e 404 `EVENT_NOT_FOUND` para não membro ou evento inexistente.
- **AC-09** — `ApplicationModules.verify()` passa; `tasks` depende de `events` e `users`, e `events` não depende de `tasks`.

## Cenários

| ID | Ação | Resultado esperado | AC |
|---|---|---|---|
| AV-01 | Aplicar a migração e consultar o catálogo | tabela, FKs, defaults e índices existem | AC-01 |
| AV-02 | Criar tarefa válida, sem `title`, sem `status` e com responsável não membro | 201; 422 nos inválidos, sem gravar | AC-02 |
| AV-03 | Listar com `status`, `priority`, `assigneeId`, `overdue=true` e `sort` inválido | página filtrada; 400 `MALFORMED_REQUEST` | AC-03 |
| AV-04 | Consultar tarefa vencida e tarefa de outro evento | `overdue=true` sem mudança no banco; 404 | AC-04 |
| AV-05 | `PATCH` em tarefa `DONE` mudando `status` e mudando `title` | 200 na reabertura; 409 `TASK_DONE_IMMUTABLE` no outro, sem alterar | AC-05 |
| AV-06 | Excluir tarefa e tentar excluir de outro evento | 204; 404 | AC-06 |
| AV-07 | Criar tarefas em vários status/prazos e consultar métricas | contadores e 5 próximas coerentes | AC-07 |
| AV-08 | Chamar rotas sem token e como não membro | 401 e 404 `EVENT_NOT_FOUND` | AC-08 |
| AV-09 | Verificar módulos | `verify()` passa; `events` não depende de `tasks` | AC-09 |

## Mudança de contrato

- Antes: `tasks.md` §5.4 dizia apenas que tarefa `DONE` não podia ser editada, exceto para reabrir, sem status observável nem código; §8 não listava exceção para isso; §3 não definia `AssigneeSummary` nem `UpcomingTaskSummary`; §4 não fixava ordenação padrão; `api.md` §6 não tinha o código.
- Depois: `PATCH` em `DONE` só aceita `status` para `TODO`/`IN_PROGRESS`/`CANCELLED`; demais alterações respondem 409 `TASK_DONE_IMMUTABLE`, código acrescentado a `api.md` §6 e a `tasks.md` §8; `AssigneeSummary` e `UpcomingTaskSummary` ganham campos; a listagem tem padrão `dueDate,asc` com desempate por `id`.
- Motivo: tornar a regra observável e testável, sem inventar endpoints.

Aprovado pelo responsável pelo projeto em 2026-12-14

## Questões em aberto

- Nenhuma.

## Plano

1. Migração `V9__tasks_core.sql`.
2. Entidade, repositório, enums, DTOs e exceções.
3. Serviço, autorização por membro e controller com OpenAPI.
4. Testes com as tags da feature; suíte completa no contêiner Maven contra o Compose.
5. `scripts/check-docs.sh`, evidências e entrega.

## Evidências

- Data: 2026-12-14
- Comando: `docker run --rm --network host --user "$(id -u):$(id -g)" -e HOME=/tmp/home -e MAVEN_CONFIG=/tmp/home/.m2 -v ~/.m2:/tmp/home/.m2 -v "$PWD/apps/api":/workspace -w /workspace maven:3.9-eclipse-temurin-21 mvn -B -Duser.home=/tmp/home verify`, com `postgres` e `redis` do Compose de pé
- Resultado: Tests run: 247, Failures: 0, Errors: 0, Skipped: 0 (BUILD SUCCESS); Spotless: check limpo
- Commit ou PR verificado: `f1fe3d6` (`feat(tasks): add task checklist core with metrics and done-task rule (feature tasks-core)`); mudança de contrato aprovada e aplicada em `f85b63f`
- Migrações criadas: `V9__tasks_core.sql` — tabela `tasks`, FKs em cascata/`SET NULL`, defaults `TODO`/`MEDIUM` e índices
- Cenários `manual:` executados (desta feature e os não revogados de delivered/): não há

| Critério | Resultado | Prova |
|---|---|---|
| AC-01 | verde | `TasksMigrationIT` (`tasks-core.AC-01`) |
| AC-02 | verde | `TaskControllerIT` (`tasks-core.AC-02`), `TaskServiceTest` (`tasks-core.AC-02`) |
| AC-03 | verde | `TaskControllerIT` (`tasks-core.AC-03`) |
| AC-04 | verde | `TaskControllerIT` (`tasks-core.AC-04`), `TaskServiceTest` (`tasks-core.AC-04`) |
| AC-05 | verde | `TaskControllerIT` (`tasks-core.AC-05`), `TaskServiceTest` (`tasks-core.AC-05`) |
| AC-06 | verde | `TaskControllerIT` (`tasks-core.AC-06`) |
| AC-07 | verde | `TaskControllerIT` (`tasks-core.AC-07`), `TaskServiceTest` (`tasks-core.AC-07`) |
| AC-08 | verde | `TaskControllerIT` (`tasks-core.AC-08`) |
| AC-09 | verde | `ApplicationModulesTest` (`tasks-core.AC-09`) |
