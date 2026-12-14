# Feature: Dashboard do evento

> Estado: entregue em 2026-12-11
> Tipo: feature
> Módulos: events, guests

## Problema e escopo

O casal precisa ver, em uma única tela, o resumo do evento: contagem de convidados, orçamento, próximas tarefas e alertas. O endpoint já está previsto em `events.md` §4, mas nunca foi implementado. Esta feature o entrega com os dados de convidados já disponíveis e com portas para `budget` e `tasks`, que ainda não têm código.

### Incluído

- `GET /api/v1/events/{id}/dashboard` com autorização por membro e 404 `EVENT_NOT_FOUND`.
- `daysUntilWedding` calculado em tempo real conforme `events.md` §5.5.
- Agregação de convidados via porta declarada pelo `events` e implementada pelo `guests`.
- Portas de orçamento e tarefas declaradas pelo `events`, com implementações temporárias que devolvem zeros/listas vazias.
- Alertas `BUDGET_EXCEEDED`, `RSVP_PENDING` e `TASK_OVERDUE` por condição maior que zero.
- Cache Redis por evento com TTL configurável (padrão 60 s).

### Fora

- Implementação real de `budget` e `tasks`: tabelas, CRUD e endpoints dos dois módulos.
- Invalidação ativa do cache: a atualização só expira por TTL.
- Integração com o dashboard com dados de orçamento e tarefas enquanto os módulos não existem (valores zero/vazio).
- Locais e cronograma no dashboard (spec `events.md` §3 não os inclui).

## Referências

- Spec: [events.md](../../specs/events.md) §3, §4, §5, §6 e §9; [guests.md](../../specs/guests.md) §6; [budget.md](../../specs/budget.md) §7; [tasks.md](../../specs/tasks.md) §6; [api.md](../../specs/api.md) §5
- ADR: nenhum

## Critérios de aceite

- **AC-01** — `GET /api/v1/events/{eventId}/dashboard` por membro responde 200 com `eventId`, `weddingDate`, `daysUntilWedding`, `guests` (`total`, `confirmed`, `pending`, `declined`), `budget` (`planned`, `spent`, `remaining`, `percentUsed`), `upcomingTasks` (array) e `alerts` (array de `type` e `message`); sem token responde 401 e não membro ou evento inexistente responde 404 `EVENT_NOT_FOUND`.
- **AC-02** — `daysUntilWedding` é o número de dias entre hoje no fuso `app.events.time-zone` (padrão `America/Sao_Paulo`) e `weddingDate`: zero no dia, negativo depois do casamento e `null` sem data.
- **AC-03** — `GuestMetricsQuery` e `GuestMetricsData` são declaradas em `events.api` e implementadas pelo `guests` sem que o `events` dependa do módulo `guests`; `ApplicationModules.verify()` passa, resolvendo a dívida `modulos-ciclo`.
- **AC-04** — `BudgetMetricsQuery`, `TaskMetricsQuery` e `UpcomingTasksQuery` são declaradas em `events.api`; enquanto `budget` e `tasks` não existem, implementações temporárias no `events` devolvem `planned=spent=remaining=0`, `percentUsed=0`, `overdue=0` e `upcomingTasks=[]`.
- **AC-05** — Um alerta `BUDGET_EXCEEDED` é emitido quando `spent > planned`, um `RSVP_PENDING` quando `guests.pending > 0` e um `TASK_OVERDUE` quando houver tarefa vencida; a mensagem de cada um traz a contagem ou o valor observado, e nenhum alerta é emitido quando a condição não se verifica.
- **AC-06** — O resultado é cacheado no Redis na chave `dashboard:{eventId}` com TTL de `app.dashboard.cache-ttl-seconds` (padrão 60); duas consultas ao mesmo evento dentro da janela consultam as portas uma única vez.

## Cenários

| ID | Ação | Resultado esperado | AC |
|---|---|---|---|
| AV-01 | Membro consulta o dashboard de evento com convidados e RSVPs | 200 com todos os campos e métricas de convidados coerentes | AC-01 |
| AV-02 | Consultar sem token e como não membro | 401 e 404 `EVENT_NOT_FOUND`, respectivamente | AC-01 |
| AV-03 | Consultar evento com data futura, igual a hoje, passada e sem data | `daysUntilWedding` positivo, zero, negativo e `null` | AC-02 |
| AV-04 | Verificar módulos e chamar `GuestMetricsQuery` | `verify()` passa, `events` não depende de `guests`, porta devolve as métricas do evento | AC-03 |
| AV-05 | Consultar dashboard sem dados de budget/tasks | `budget` zerado, nenhum alerta de tarefa e `upcomingTasks` vazio | AC-04 |
| AV-06 | Mockar portas com gasto acima do planejado, convidados pendentes e tarefa vencida | Três alertas com os tipos e mensagens esperados; sem condição, lista vazia | AC-05 |
| AV-07 | Consultar o mesmo evento duas vezes dentro do TTL | Porta de convidados chamada uma vez; chave Redis existe com TTL próximo de 60 s | AC-06 |

## Mudança de contrato

- Antes: `events.md` §5.4 e §9, `guests.md` §6, `budget.md` §7 e `tasks.md` §6 declaravam as APIs públicas nos módulos provedores (`GuestPublicApi`, `BudgetPublicApi`, `TaskPublicApi`), consumidas diretamente pelo `events`; isso cria ciclo com `guests`, que já consome `EventPublicApi`.
- Depois: as portas consumidas pelo dashboard são declaradas no `events.api` (`GuestMetricsQuery`, `BudgetMetricsQuery`, `TaskMetricsQuery`, `UpcomingTasksQuery`) e implementadas pelos módulos provedores, no mesmo padrão de `users.api.EventOwnershipQuery`. `GuestPublicApi`, `BudgetPublicApi` e `TaskPublicApi` permanecem como APIs dos seus módulos. A dívida `modulos-ciclo` sai do status.
- Motivo: evitar dependência circular entre `events` e `guests` e manter a inversão de dependência já adotada no projeto, sem desativar `ApplicationModules.verify()`.

Aprovado pelo responsável pelo projeto em 2026-12-11

## Questões em aberto

- Nenhuma.

## Plano

1. Declarar as três portas e seus tipos de dados em `events.api`; adaptador do `guests`.
2. Implementações temporárias de budget/tarefas no `events`.
3. `DashboardResponse`, service com cache e alertas, controller com documentação OpenAPI.
4. Editar as specs no lugar em commit `docs(spec): ... (feature events-dashboard)`, antes de a feature ficar pronta.
5. Testes com as tags da feature; suíte completa no contêiner Maven contra o Compose.
6. `scripts/check-docs.sh`, evidências e entrega.

## Evidências

- Data: 2026-12-11
- Comando: `docker run --rm --network host --user "$(id -u):$(id -g)" -e HOME=/tmp/home -e MAVEN_CONFIG=/tmp/home/.m2 -v ~/.m2:/tmp/home/.m2 -v "$PWD/apps/api":/workspace -w /workspace maven:3.9-eclipse-temurin-21 mvn -B -Duser.home=/tmp/home -DREDIS_PORT=6380 verify`, com `postgres` e `redis` do Compose de pé (Redis publicado em 6380 no host)
- Resultado: Tests run: 224, Failures: 0, Errors: 0, Skipped: 0 (BUILD SUCCESS); Spotless: check limpo
- Commit ou PR verificado: `cc16dd5` (`feat(events): add event dashboard with inverted ports and Redis cache (feature events-dashboard)`); mudança de contrato aprovada e aplicada em `6ad6c64`
- Migrações criadas: nenhuma
- Cenários `manual:` executados (desta feature e os não revogados de delivered/): não há

| Critério | Resultado | Prova |
|---|---|---|
| AC-01 | verde | `EventDashboardIT` (`events-dashboard.AC-01`), `EventDashboardServiceTest` (`events-dashboard.AC-01`) |
| AC-02 | verde | `EventDashboardServiceTest` (`events-dashboard.AC-02`), `EventDashboardIT` (`events-dashboard.AC-02`) |
| AC-03 | verde | `ApplicationModulesTest` (`events-dashboard.AC-03`), `EventDashboardIT` (`events-dashboard.AC-03`) |
| AC-04 | verde | `EventDashboardIT` (`events-dashboard.AC-04`) |
| AC-05 | verde | `EventDashboardServiceTest` (`events-dashboard.AC-05`) |
| AC-06 | verde | `EventDashboardServiceTest` (`events-dashboard.AC-06`), `EventDashboardIT` (`events-dashboard.AC-06`) |
