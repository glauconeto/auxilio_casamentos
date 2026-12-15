# Feature: Núcleo de orçamento (categorias e despesas)

> Estado: entregue em 2026-12-14
> Tipo: feature
> Módulos: budget, events, shared

## Problema e escopo

O casal precisa planejar o orçamento por categoria e registrar despesas com valor, data e status. Esta é a primeira fatia do módulo `budget`: cria o schema, o CRUD de categorias e despesas, o resumo do orçamento e a listagem paginada de despesas. Eventos de criação de categorias padrão, a API de métricas do dashboard e o relatório ficam para fatias seguintes.

### Incluído

- Migração com `budget_categories`, `expenses` e a tabela `vendors` em forma de scaffold (colunas da spec de `vendors`), para a FK `expenses.vendor_id`.
- CRUD de categorias (`POST`, `PATCH`, `DELETE`) e resumo `GET /events/{id}/budget`.
- CRUD de despesas (`POST`, `GET` paginado, `GET` detalhe, `PATCH`, `DELETE`).
- `spentAmount` somando `PAID` e `PENDING`; `status` `OVERDUE` calculado em tempo real.
- Exceções de domínio, validação de `vendor_id` contra o scaffold e autorização por membro via `EventPublicApi`.
- DTOs, `@Schema`/`@Operation`/`@ApiResponse` e testes com tags.

### Fora

- Categorias padrão no `EventCreatedEvent` e implementação de `BudgetMetricsQuery` (fatia `budget-events-api`).
- `GET /events/{id}/budget/report` (fatia `budget-report`).
- Módulo `vendors`: CRUD, contratos e `VendorPublicApi`; a tabela scaffold é assumida por ele sem mudança de schema.
- Exclusão de comprovantes no `EventDeletedEvent` (depende de storage, que não existe).
- Exportação de relatório.

## Referências

- Spec: [budget.md](../../specs/budget.md) §1 a §7; [vendors.md](../../specs/vendors.md) §2; [events.md](../../specs/events.md) §6 e §9; [api.md](../../specs/api.md) §3, §4, §5 e §12; [shared.md](../../specs/shared.md) §2
- ADR: nenhum

## Critérios de aceite

- **AC-01** — A migração cria `budget_categories`, `expenses` e o scaffold de `vendors`, com `expenses.vendor_id` referenciando `vendors(id)` em `ON DELETE SET NULL` e `expenses.event_id`/`budget_categories.event_id` em `ON DELETE CASCADE`; `expenses.status` tem default `PENDING`.
- **AC-02** — `POST /api/v1/events/{eventId}/budget/categories` por membro responde 201 com `BudgetCategoryResponse`; `name` em branco/acima de 100 e `plannedAmount` negativo respondem 422 `VALIDATION_ERROR` sem gravar.
- **AC-03** — `GET /api/v1/events/{eventId}/budget` por membro responde 200 com `totalPlanned`, `totalSpent`, `totalRemaining`, `percentUsed`, a lista de categorias e `upcomingDue` (despesas `PENDING` com `due_date` entre hoje e hoje+7); `spentAmount` soma despesas `PAID` e `PENDING` (inclusive as calculadas `OVERDUE`).
- **AC-04** — `PATCH /api/v1/events/{eventId}/budget/categories/{categoryId}` por membro atualiza os campos enviados (ausente ou `null` preserva), respondendo 200; `DELETE` responde 204; categoria de outro evento ou inexistente responde 404 `NOT_FOUND`.
- **AC-05** — `DELETE` de categoria com despesas vinculadas responde 409 `BUDGET_CATEGORY_HAS_EXPENSES` com `details` listando as despesas; nada é apagado.
- **AC-06** — `POST /api/v1/events/{eventId}/expenses` por membro responde 201 com `ExpenseResponse`; categoria inexistente/de outro evento responde 404 `NOT_FOUND`, `amount` abaixo de 0,01 responde 422 `VALIDATION_ERROR` e `vendorId` inexistente ou de outro evento responde 422 `VALIDATION_ERROR`, sempre sem gravar; `status=OVERDUE` no corpo é recusado com 422 porque é derivado.
- **AC-07** — `GET /api/v1/events/{eventId}/expenses` por membro responde 200 com envelope paginado e os filtros `categoryId`, `status`, `from`, `to`, `sort` (`expenseDate`, `amount`, padrão `expenseDate,desc`); `size>100` e `sort` inválido respondem 400.
- **AC-08** — `GET /api/v1/events/{eventId}/expenses/{expenseId}` responde 200; despesa com `due_date` passado e status `PENDING` é devolvida com `status=OVERDUE` sem alterar o banco; despesa de outro evento responde 404 `NOT_FOUND`.
- **AC-09** — `PATCH` e `DELETE` de despesa por membro respondem 200 e 204; `DELETE` de despesa de outro evento responde 404 `NOT_FOUND`.
- **AC-10** — Todas as rotas respondem 401 sem Bearer e 404 `EVENT_NOT_FOUND` para não membro ou evento inexistente.
- **AC-11** — `ApplicationModules.verify()` passa e `budget` depende de `events`, sem que `events` dependa de `budget`.

## Cenários

| ID | Ação | Resultado esperado | AC |
|---|---|---|---|
| AV-01 | Aplicar a migração e consultar o catálogo | as três tabelas, FKs, índices e o default `PENDING` existem | AC-01 |
| AV-02 | Criar categoria válida e com `name` em branco e `plannedAmount` negativo | 201 com a resposta; 422 sem gravar nos inválidos | AC-02 |
| AV-03 | Criar despesas PAID, PENDING e vencidas; consultar o resumo | totais e `percentUsed` coerentes; `upcomingDue` com as de 7 dias | AC-03 |
| AV-04 | Atualizar e excluir categoria; excluir categoria com despesa | 200/204; 409 com `details` e nada apagado | AC-04, AC-05 |
| AV-05 | Criar despesa com categoria alheia, `amount=0` e `vendorId` inexistente | 404/422 sem gravar | AC-06 |
| AV-06 | Listar despesas com filtros e `sort` inválido | página filtrada e 400 `MALFORMED_REQUEST` | AC-07 |
| AV-07 | Consultar despesa vencida e despesa de outro evento | `OVERDUE` no banco permanece `PENDING`; 404 | AC-08 |
| AV-08 | Atualizar e excluir despesa | 200/204 | AC-09 |
| AV-09 | Chamar as rotas sem token e como não membro | 401 e 404 `EVENT_NOT_FOUND` | AC-10 |
| AV-10 | Verificar módulos | `verify()` passa; `events` não depende de `budget` | AC-11 |

## Mudança de contrato

- Antes: `budget.md` §2 exigia que a tabela `vendors` existisse antes, §5.2 citava despesas canceladas sem que `ExpenseStatus` tivesse `CANCELLED`, §5.7 validava `vendor_id` via `VendorPublicApi` e §9 não definia status para `vendorId` inválido; `shared.md` §2 não previa `details` em exceções de domínio.
- Depois: o `budget` cria o scaffold de `vendors` na sua migração, com as colunas de `vendors.md` §2, para a FK; a regra 2 deixa de citar canceladas; a validação de `vendorId` consulta o scaffold (422 `VALIDATION_ERROR` quando não existe ou não pertence ao evento) até o `VendorPublicApi` existir; `ApiException` passa a aceitar `details` opcionais, usados pelo 409 de categoria com despesas. O módulo `vendors` assume o scaffold sem alterar schema.
- Motivo: destravar `budget` sem implementar `vendors` inteiro, preservando a FK e a validação observável; corrigir a divergência `budget-cancelada`; dar ao 409 a lista exigida pela spec.

Aprovado pelo responsável pelo projeto em 2026-12-14

## Questões em aberto

- Nenhuma.

## Plano

1. Migração `V10` (scaffold `vendors`, `budget_categories`, `expenses`) e ajuste de `ApiException`/`GlobalExceptionHandler` para `details`.
2. Entidades, repositórios, DTOs e exceções.
3. Serviços, autorização por membro e controllers com OpenAPI.
4. Testes com as tags da feature; suíte completa no contêiner Maven contra o Compose.
5. `scripts/check-docs.sh`, evidências e entrega.

## Evidências

- Data: 2026-12-14
- Comando: `docker run --rm --network host --user "$(id -u):$(id -g)" -e HOME=/tmp/home -e MAVEN_CONFIG=/tmp/home/.m2 -v ~/.m2:/tmp/home/.m2 -v "$PWD/apps/api":/workspace -w /workspace maven:3.9-eclipse-temurin-21 mvn -B -Duser.home=/tmp/home verify`, com `postgres` e `redis` do Compose de pé
- Resultado: Tests run: 244, Failures: 0, Errors: 0, Skipped: 0 (BUILD SUCCESS); Spotless: check limpo
- Commit ou PR verificado: `8b33d58` (`feat(budget): add categories, expenses and budget summary (feature budget-core)`)
- Migrações criadas: `V10__budget_core.sql` — scaffold de `vendors`, `budget_categories` e `expenses` com FKs, defaults e índices
- Cenários `manual:` executados (desta feature e os não revogados de delivered/): não há

| Critério | Resultado | Prova |
|---|---|---|
| AC-01 | verde | `BudgetsMigrationIT` (`budget-core.AC-01`) |
| AC-02 | verde | `BudgetControllerIT` (`budget-core.AC-02`) |
| AC-03 | verde | `BudgetControllerIT` (`budget-core.AC-03`), `BudgetServiceTest` (`budget-core.AC-03`) |
| AC-04 | verde | `BudgetControllerIT` (`budget-core.AC-04`) |
| AC-05 | verde | `BudgetControllerIT` (`budget-core.AC-05`) |
| AC-06 | verde | `ExpenseControllerIT` (`budget-core.AC-06`) |
| AC-07 | verde | `ExpenseControllerIT` (`budget-core.AC-07`) |
| AC-08 | verde | `ExpenseControllerIT` (`budget-core.AC-08`) |
| AC-09 | verde | `ExpenseControllerIT` (`budget-core.AC-09`) |
| AC-10 | verde | `BudgetControllerIT` (`budget-core.AC-10`), `ExpenseControllerIT` (`budget-core.AC-10`) |
| AC-11 | verde | `ApplicationModulesTest` (`budget-core.AC-11`) |
