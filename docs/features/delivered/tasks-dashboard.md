# Feature: Tarefas no dashboard

> Estado: entregue em 2026-12-14
> Tipo: feature
> Módulos: tasks, events

## Problema e escopo

O dashboard já agrega convidados e está preparado para tarefas, mas usa implementações neutras (`ZeroTaskMetricsQuery`, `EmptyUpcomingTasksQuery`). Esta fatia liga as portas declaradas pelo `events` ao `tasks`, remove os fallbacks e faz o dashboard devolver contadores e próximas tarefas reais.

### Incluído

- `TaskMetricsQuery` e `UpcomingTasksQuery` implementadas pelo `tasks`, com os mesmos contadores de `GET /events/{id}/tasks/metrics`.
- Remoção de `ZeroTaskMetricsQuery` e `EmptyUpcomingTasksQuery` do `events`.
- Alerta `TASK_OVERDUE` do dashboard alimentado por tarefas reais.

### Fora

- `BudgetMetricsQuery`: continua com o fallback zero até o módulo `budget` (branch próprio).
- Cache do dashboard: segue com TTL de 60 s, sem invalidação.

## Referências

- Spec: [tasks.md](../../specs/tasks.md) §6; [events.md](../../specs/events.md) §5 e §9; [api.md](../../specs/api.md) §3
- ADR: nenhum

## Critérios de aceite

- **AC-01** — `TaskMetricsQuery.getMetrics(eventId)` devolve `total`, `done`, `inProgress`, `todo` e `overdue` iguais aos de `GET /events/{id}/tasks/metrics`; `UpcomingTasksQuery.getUpcoming(eventId, limit)` devolve as tarefas futuras por `dueDate` (sem `DONE`/`CANCELLED`), limitadas, com o nome do responsável.
- **AC-02** — Não existem mais os beans `ZeroTaskMetricsQuery` nem `EmptyUpcomingTasksQuery`; o contexto tem exatamente uma implementação de cada porta, a do `tasks`.
- **AC-03** — `ApplicationModules.verify()` passa; `events` não depende de `tasks` e `tasks` depende de `events` e `users`.
- **AC-04** — `GET /api/v1/events/{id}/dashboard` por membro devolve `upcomingTasks` e os contadores de tarefas reais, e emite `TASK_OVERDUE` quando houver tarefa atrasada; sem token 401 e não membro 404 `EVENT_NOT_FOUND`.

## Cenários

| ID | Ação | Resultado esperado | AC |
|---|---|---|---|
| AV-01 | Criar tarefas e chamar `TaskMetricsQuery` e `UpcomingTasksQuery` | contadores e próximas coerentes com a API de tarefas | AC-01 |
| AV-02 | Inspecionar o contexto | uma implementação por porta, do `tasks`; fallbacks ausentes | AC-02 |
| AV-03 | Verificar módulos | `verify()` passa; `events` não depende de `tasks` | AC-03 |
| AV-04 | Consultar o dashboard com tarefa atrasada e próxima | `upcomingTasks` real e alerta `TASK_OVERDUE` | AC-04 |

## Mudança de contrato

Nenhuma. As portas já estão declaradas em `events.api` e `tasks.md` §6 diz que o `tasks` as implementa; esta feature só liga a implementação e remove o fallback.

## Questões em aberto

- Nenhuma.

## Plano

1. Expor `metrics`/`upcoming` no `TaskService` e criar o adaptador em `tasks`.
2. Remover os fallbacks do `events`.
3. Testes de porta, dashboard e módulos; suíte completa no contêiner Maven.
4. `scripts/check-docs.sh`, evidências e entrega.

## Evidências

- Data: 2026-12-14
- Comando: `docker run --rm --network host --user "$(id -u):$(id -g)" -e HOME=/tmp/home -e MAVEN_CONFIG=/tmp/home/.m2 -v ~/.m2:/tmp/home/.m2 -v "$PWD/apps/api":/workspace -w /workspace maven:3.9-eclipse-temurin-21 mvn -B -Duser.home=/tmp/home verify`, com `postgres` e `redis` do Compose de pé
- Resultado: Tests run: 252, Failures: 0, Errors: 0, Skipped: 0 (BUILD SUCCESS); Spotless: check limpo
- Commit ou PR verificado: `f19f77a` (`feat(tasks): implement dashboard task ports and drop events fallbacks (feature tasks-dashboard)`)
- Migrações criadas: nenhuma
- Cenários `manual:` executados (desta feature e os não revogados de delivered/): não há

| Critério | Resultado | Prova |
|---|---|---|
| AC-01 | verde | `TaskDashboardPortsIT` (`tasks-dashboard.AC-01`) |
| AC-02 | verde | `TaskDashboardPortsIT` (`tasks-dashboard.AC-02`) |
| AC-03 | verde | `ApplicationModulesTest` (`tasks-dashboard.AC-03`) |
| AC-04 | verde | `EventDashboardTasksIT` (`tasks-dashboard.AC-04`) |
