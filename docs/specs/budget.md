# Spec — Módulo `budget`

> Pacote: `com.auxiliocasamento.budget`
> Responsabilidade: orçamento total, categorias de gastos, registro de despesas, comparativo planejado vs. realizado.

---

## 1. Responsabilidades

- Definição do orçamento total e por categoria.
- Registro de despesas com valor, data, fornecedor e status de pagamento.
- Comparativo planejado × realizado por categoria.
- Alertas de estouro de orçamento.
- Relatório exportável.
- Métricas de orçamento para o dashboard.

---

## 2. Modelo de dados

O módulo é dono das tabelas `budget_categories` e `expenses`. `expenses` referencia `vendors` (módulo `vendors`), cuja tabela precisa existir antes. Apagar o evento apaga categorias e despesas em cascata; apagar o fornecedor deixa `vendor_id` nulo.

```sql
CREATE TABLE budget_categories (
    id              UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    event_id        UUID NOT NULL REFERENCES events(id) ON DELETE CASCADE,
    name            VARCHAR(100) NOT NULL,
    planned_amount  DECIMAL(12,2) NOT NULL DEFAULT 0,
    color           VARCHAR(7),    -- hex color para UI, ex.: #3B82F6
    sort_order      INT NOT NULL DEFAULT 0,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE expenses (
    id              UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    event_id        UUID NOT NULL REFERENCES events(id) ON DELETE CASCADE,
    category_id     UUID NOT NULL REFERENCES budget_categories(id),
    vendor_id       UUID REFERENCES vendors(id) ON DELETE SET NULL,
    description     VARCHAR(500) NOT NULL,
    amount          DECIMAL(12,2) NOT NULL,
    expense_date    DATE NOT NULL,
    due_date        DATE,
    status          VARCHAR(20) NOT NULL DEFAULT 'PENDING',  -- PENDING | PAID | OVERDUE
    receipt_url     VARCHAR(500),    -- comprovante no storage
    notes           TEXT,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_budget_categories_event ON budget_categories(event_id);
CREATE INDEX idx_expenses_event ON expenses(event_id);
CREATE INDEX idx_expenses_category ON expenses(category_id);
CREATE INDEX idx_expenses_vendor ON expenses(vendor_id);
CREATE INDEX idx_expenses_due_date ON expenses(due_date) WHERE status = 'PENDING';
```

### Status de despesa (`ExpenseStatus`)
- `PENDING` — previsto, ainda não pago
- `PAID` — quitado
- `OVERDUE` — vencido (calculado: `due_date < hoje AND status = PENDING`)

---

## 3. DTOs

### `CreateBudgetCategoryRequest`
```java
record CreateBudgetCategoryRequest(
    @NotBlank @Size(max = 100) String name,
    @NotNull @DecimalMin("0") BigDecimal plannedAmount,
    @Pattern(regexp = "^#[0-9A-Fa-f]{6}$") String color,
    int sortOrder
) {}
```

### `UpdateBudgetCategoryRequest`
```java
record UpdateBudgetCategoryRequest(
    @Size(max = 100) String name,
    @DecimalMin("0") BigDecimal plannedAmount,
    @Pattern(regexp = "^#[0-9A-Fa-f]{6}$") String color,
    Integer sortOrder
) {}
```

### `BudgetCategoryResponse`
```java
record BudgetCategoryResponse(
    UUID id,
    String name,
    BigDecimal plannedAmount,
    BigDecimal spentAmount,     // soma das despesas PAID + PENDING da categoria
    BigDecimal remainingAmount, // plannedAmount - spentAmount
    boolean overBudget,
    String color,
    int sortOrder
) {}
```

### `CreateExpenseRequest`
```java
record CreateExpenseRequest(
    @NotNull UUID categoryId,
    UUID vendorId,
    @NotBlank @Size(max = 500) String description,
    @NotNull @DecimalMin("0.01") BigDecimal amount,
    @NotNull LocalDate expenseDate,
    LocalDate dueDate,
    @NotNull ExpenseStatus status,
    @Size(max = 500) String receiptUrl,
    @Size(max = 2000) String notes
) {}
```

### `UpdateExpenseRequest`
```java
record UpdateExpenseRequest(
    UUID categoryId,
    UUID vendorId,
    @Size(max = 500) String description,
    @DecimalMin("0.01") BigDecimal amount,
    LocalDate expenseDate,
    LocalDate dueDate,
    ExpenseStatus status,
    @Size(max = 500) String receiptUrl,
    @Size(max = 2000) String notes
) {}
```

### `ExpenseResponse`
```java
record ExpenseResponse(
    UUID id,
    UUID categoryId,
    String categoryName,
    UUID vendorId,
    String vendorName,
    String description,
    BigDecimal amount,
    LocalDate expenseDate,
    LocalDate dueDate,
    ExpenseStatus status,
    String receiptUrl,
    String notes,
    Instant createdAt
) {}
```

### `BudgetSummaryResponse` (dashboard)
```java
record BudgetSummaryResponse(
    BigDecimal totalPlanned,
    BigDecimal totalSpent,
    BigDecimal totalRemaining,
    int percentUsed,
    List<BudgetCategoryResponse> categories,
    List<ExpenseSummary> upcomingDue   // vencendo nos próximos 7 dias
) {}
```

---

## 4. Endpoints

Base: `/api/v1`

O papel `ASSESSOR` apenas **lê** o financeiro: toda escrita (categorias e despesas) exige `OWNER`.

### Categorias

| Método | Path | Papel mínimo | Descrição |
|--------|------|-------------|-----------|
| `GET`    | `/events/:id/budget` | `COLLABORATOR` | Resumo de orçamento + categorias |
| `POST`   | `/events/:id/budget/categories` | `OWNER` | Cria categoria |
| `PATCH`  | `/events/:id/budget/categories/:catId` | `OWNER` | Atualiza categoria |
| `DELETE` | `/events/:id/budget/categories/:catId` | `OWNER` | Remove categoria |
| `GET`    | `/events/:id/budget/report` | `ASSESSOR` | Relatório detalhado (exportável) |

### Despesas

| Método | Path | Papel mínimo | Descrição |
|--------|------|-------------|-----------|
| `GET`    | `/events/:id/expenses` | `COLLABORATOR` | Lista despesas com filtros *(paginado, `api.md` §4)* |
| `POST`   | `/events/:id/expenses` | `OWNER` | Registra despesa |
| `GET`    | `/events/:id/expenses/:expId` | `COLLABORATOR` | Detalhe da despesa |
| `PATCH`  | `/events/:id/expenses/:expId` | `OWNER` | Atualiza despesa |
| `DELETE` | `/events/:id/expenses/:expId` | `OWNER` | Remove despesa |

#### Parâmetros de filtro em `GET /events/:id/expenses`
```
?page=0&size=20
&categoryId=
&status=PENDING|PAID|OVERDUE
&vendorId=
&from=     (expense_date >=, ISO-8601)
&to=       (expense_date <=, ISO-8601)
&sort=expenseDate,desc | amount,desc
```

---

## 5. Regras de negócio

1. **Categorias padrão**: ao criar um evento (`EventCreatedEvent`), o módulo `budget` cria um conjunto de categorias padrão com `plannedAmount = 0`: Cerimônia, Recepção, Vestuário, Fotografia/Vídeo, Flores/Decoração, Música, Convites, Lua de Mel, Outros.
2. **`spentAmount`** inclui despesas `PAID` e `PENDING` (compromisso já assumido). Despesas canceladas não contam.
3. **Alerta de estouro**: `spentAmount > plannedAmount` → `overBudget = true`. O dashboard retorna a lista de categorias com `overBudget = true`.
4. **`OVERDUE`**: despesas com `due_date < today` e `status = PENDING` são retornadas com `status = OVERDUE` em tempo real (calculado no `service`, não atualizado no banco automaticamente). Uma rotina periódica pode atualizar o campo (fora da primeira entrega do módulo).
5. **Excluir categoria com despesas**: só permitido se não houver despesas vinculadas. Retornar 409 com lista das despesas.
6. `receiptUrl` aponta para o storage (módulo `shared`).
7. `vendor_id` é opcional. Se informado, valida existência via `VendorPublicApi`.
8. **Relatório** (`GET /budget/report`): retorna JSON estruturado; a exportação para PDF/CSV fica fora da primeira entrega do módulo; a fase é a do [roadmap](../DOCUMENTACAO.md).
9. **Assessor**: `ASSESSOR` só lê o financeiro; criar, alterar ou remover categorias e despesas exige `OWNER`.

---

## 6. Eventos consumidos

| Evento | Publicado por | Ação |
|--------|--------------|------|
| `EventCreatedEvent` | `events` | Cria categorias padrão |
| `EventDeletedEvent` | `events` | Apaga do storage os comprovantes (`receipt_url`) das despesas do evento |

Categorias e despesas são apagadas pela cascata do banco. Como a cascata apaga as linhas que guardam as URLs, o `EventDeletedEvent` precisa ser tratado antes do `DELETE` ou carregar o necessário.

---

## 7. API pública (inter-módulo)

```java
// com.auxiliocasamento.budget.BudgetPublicApi
public interface BudgetPublicApi {
    BudgetMetricsData getMetrics(UUID eventId);
    // BudgetMetricsData: totalPlanned, totalSpent, totalRemaining, percentUsed
}
```

Consumida pelo módulo `events` (dashboard).

---

## 8. Estrutura de pacotes

```
com.auxiliocasamento.budget/
  api/
    BudgetController.java
    ExpenseController.java
  application/
    BudgetService.java
    ExpenseService.java
    EventCreatedEventListener.java
  domain/
    BudgetCategory.java
    Expense.java
    ExpenseStatus.java    # enum: PENDING, PAID, OVERDUE
  infrastructure/
    BudgetCategoryRepository.java
    ExpenseRepository.java
  dto/
    CreateBudgetCategoryRequest.java
    UpdateBudgetCategoryRequest.java
    BudgetCategoryResponse.java
    CreateExpenseRequest.java
    UpdateExpenseRequest.java
    ExpenseResponse.java
    BudgetSummaryResponse.java
    ExpenseSummary.java
```

---

## 9. Exceções de domínio

| Classe | Situação | HTTP |
|--------|----------|------|
| `BudgetCategoryNotFoundException` | Categoria não encontrada | 404 |
| `ExpenseNotFoundException` | Despesa não encontrada | 404 |
| `CannotDeleteCategoryWithExpensesException` | Categoria com despesas vinculadas | 409 |

---

## 10. Testes esperados

| Tipo | Cobertura mínima |
|------|-----------------|
| `BudgetServiceTest` | Cálculo de `spentAmount`, `remainingAmount`, `overBudget`; criação de categorias padrão; remoção dos comprovantes na exclusão do evento |
| `ExpenseServiceTest` | CRUD, cálculo de OVERDUE, validação de categoria |
| `BudgetControllerIT` | Contrato HTTP + autorização (inclusive `ASSESSOR` sem escrita) |
| Módulo | `ApplicationModules.verify()` |
