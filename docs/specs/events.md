# Spec — Módulo `events`

> Pacote: `com.auxiliocasamento.events`
> Responsabilidade: casamento/evento, membros e papéis, locais, cronograma do dia, dashboard de métricas agregadas.

---

## 1. Responsabilidades

- CRUD de eventos (casamentos).
- Gerenciamento de membros do evento com papéis (`EventMember`).
- Locais do evento (cerimônia, recepção, etc.).
- Cronograma do dia (itens de timeline).
- Dashboard com métricas agregadas em tempo real.
- Autorização baseada em papel dentro do contexto de um evento.

---

## 2. Modelo de dados

O módulo é dono das tabelas `events`, `event_members`, `event_locations` e `event_schedule_items`.

### Tabela `events`

| Campo | Tipo | Restrições |
|-------|------|------------|
| `id` | `UUID` | Chave primária, gerada automaticamente |
| `owner_id` | `UUID` | Obrigatório; referencia `users(id)` com `ON DELETE RESTRICT`; titular principal; indexado |
| `title` | `VARCHAR(255)` | Obrigatório |
| `description` | `TEXT` | Opcional |
| `wedding_date` | `DATE` | Opcional |
| `created_at` | `TIMESTAMPTZ` | Obrigatório, preenchido automaticamente |
| `updated_at` | `TIMESTAMPTZ` | Obrigatório, preenchido automaticamente |

Efeitos de remoção: apagar um evento apaga em cascata seus membros, locais e itens de cronograma (as tabelas de outros módulos declaram a própria regra na spec do módulo). Apagar um usuário é recusado pelo banco enquanto ele for `owner_id` de algum evento; quando permitido, suas participações em `event_members` saem em cascata.

### Demais tabelas (rascunho de DDL)

```sql
CREATE TABLE event_members (
    id          UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    event_id    UUID NOT NULL REFERENCES events(id) ON DELETE CASCADE,
    user_id     UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    role        VARCHAR(50) NOT NULL,   -- OWNER | ASSESSOR | COLLABORATOR | VENDOR
    invited_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (event_id, user_id)
);

CREATE TABLE event_locations (
    id          UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    event_id    UUID NOT NULL REFERENCES events(id) ON DELETE CASCADE,
    type        VARCHAR(50) NOT NULL,   -- CEREMONY | RECEPTION | AFTER_PARTY | OTHER
    name        VARCHAR(255) NOT NULL,
    address     TEXT,
    maps_url    VARCHAR(500),
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE event_schedule_items (
    id          UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    event_id    UUID NOT NULL REFERENCES events(id) ON DELETE CASCADE,
    title       VARCHAR(255) NOT NULL,
    start_at    TIMESTAMPTZ NOT NULL,
    end_at      TIMESTAMPTZ,
    location    VARCHAR(255),
    notes       TEXT,
    sort_order  INT NOT NULL DEFAULT 0,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_event_members_event ON event_members(event_id);
CREATE INDEX idx_event_members_user ON event_members(user_id);
CREATE INDEX idx_schedule_event ON event_schedule_items(event_id, sort_order);
```

---

## 3. DTOs

### `CreateEventRequest`
```java
record CreateEventRequest(
    @NotBlank @Size(max = 255) String title,
    @Size(max = 1000) String description,
    LocalDate weddingDate
) {}
```

`title` é gravado sem os espaços das pontas; em branco depois de aparado é inválido (422). `weddingDate` fora do formato `AAAA-MM-DD` é JSON malformado (400 `MALFORMED_REQUEST`). Data passada é aceita.

### `UpdateEventRequest`

Corpo do `PATCH`, com três campos. Cada um distingue **ausente**, **`null` explícito** e **valor**, como o `UpdateProfileRequest` (`users.md` §3):

| Campo | Ausente | `null` | Valor |
|---|---|---|---|
| `title` | preserva o valor atual | inválido (422) | espaços das pontas removidos antes de validar; 1 a 255 caracteres; em branco é inválido (422) |
| `description` | preserva o valor atual | remove a descrição | até 1000 caracteres |
| `weddingDate` | preserva o valor atual | remove a data | `AAAA-MM-DD`; data passada é aceita |

Outros campos (`id`, `ownerId` etc.) são ignorados. Com 422, nada é alterado; `updated_at` só avança quando algum valor muda.

### `EventResponse`
```java
record EventResponse(
    UUID id,
    String title,
    String description,
    LocalDate weddingDate,       // null quando não há data
    Integer daysUntilWedding,    // null quando não há data (§5, regra 5)
    List<EventLocationResponse> locations,
    Instant createdAt
) {}
```

### `EventMemberRequest`
```java
record EventMemberRequest(
    @NotBlank @Email String email,
    @NotNull EventRole role
) {}
```

### `EventMemberResponse`
```java
record EventMemberResponse(
    UUID userId,
    String name,
    String avatarUrl,
    EventRole role,
    Instant invitedAt
) {}
```

### `EventLocationRequest`
```java
record EventLocationRequest(
    @NotNull LocationType type,
    @NotBlank @Size(max = 255) String name,
    @Size(max = 2000) String address,
    @Size(max = 500) String mapsUrl
) {}
```

### `ScheduleItemRequest`
```java
record ScheduleItemRequest(
    @NotBlank @Size(max = 255) String title,
    @NotNull Instant startAt,
    Instant endAt,
    @Size(max = 255) String location,
    @Size(max = 2000) String notes,
    int sortOrder
) {}
```

### `DashboardResponse`
```java
record DashboardResponse(
    UUID eventId,
    LocalDate weddingDate,
    int daysUntilWedding,
    GuestMetrics guests,
    BudgetMetrics budget,
    List<UpcomingTask> upcomingTasks,
    List<Alert> alerts
) {}
// GuestMetrics: total, confirmed, pending, declined
// BudgetMetrics: planned, spent, remaining, percentUsed
// UpcomingTask: id, title, dueDate, assignee
// Alert: type (BUDGET_EXCEEDED | RSVP_PENDING | TASK_OVERDUE), message
```

---

## 4. Endpoints

Base: `/api/v1/events`

Listagens marcadas como *(paginado)* seguem a paginação de `api.md` §4; as marcadas como *(array)* devolvem uma lista simples.

### Eventos

| Método | Path | Papel mínimo | Descrição |
|--------|------|-------------|-----------|
| `GET`    | `/events` | ✅ autenticado | Lista eventos do usuário *(paginado)* |
| `POST`   | `/events` | ✅ autenticado | Cria novo evento |
| `GET`    | `/events/:id` | `COLLABORATOR` | Detalhe do evento |
| `PATCH`  | `/events/:id` | `OWNER` | Atualiza dados do evento |
| `DELETE` | `/events/:id` | `OWNER` | Remove evento |
| `GET`    | `/events/:id/dashboard` | `COLLABORATOR` | Métricas agregadas |

- `GET /events` lista os eventos de que a pessoa do token é membro, em qualquer papel. `sort` aceita `title`, `weddingDate` e `createdAt`; a ordem padrão é `createdAt,desc`, com desempate por `id`. Eventos sem `weddingDate` ficam no fim nas duas direções.
- `POST /events` responde 201 com o `EventResponse`. Access token válido de conta que não existe mais responde 401 `INVALID_TOKEN` e nada é criado.
- `PATCH /events/:id` responde 200 com o `EventResponse`; `DELETE /events/:id` responde 204.
- Em toda rota com `:id`: evento inexistente ou de que a pessoa não é membro responde 404 `EVENT_NOT_FOUND`, com o mesmo corpo nos dois casos; membro com papel insuficiente responde 403 `INSUFFICIENT_ROLE`; `:id` que não é UUID responde 400 `MALFORMED_REQUEST`.

### Membros

| Método | Path | Papel mínimo | Descrição |
|--------|------|-------------|-----------|
| `GET`    | `/events/:id/members` | `COLLABORATOR` | Lista membros *(array)* |
| `POST`   | `/events/:id/members` | `OWNER` | Convida membro por e-mail |
| `PATCH`  | `/events/:id/members/:userId` | `OWNER` | Altera papel |
| `DELETE` | `/events/:id/members/:userId` | `OWNER` | Remove membro |

### Locais

| Método | Path | Papel mínimo | Descrição |
|--------|------|-------------|-----------|
| `GET`    | `/events/:id/locations` | `COLLABORATOR` | Lista locais *(array)* |
| `POST`   | `/events/:id/locations` | `ASSESSOR` | Adiciona local |
| `PATCH`  | `/events/:id/locations/:locId` | `ASSESSOR` | Atualiza local |
| `DELETE` | `/events/:id/locations/:locId` | `OWNER` | Remove local |

### Cronograma

| Método | Path | Papel mínimo | Descrição |
|--------|------|-------------|-----------|
| `GET`    | `/events/:id/schedule` | `COLLABORATOR` | Lista itens ordenados *(array)* |
| `POST`   | `/events/:id/schedule` | `ASSESSOR` | Adiciona item |
| `PATCH`  | `/events/:id/schedule/:itemId` | `ASSESSOR` | Atualiza item |
| `DELETE` | `/events/:id/schedule/:itemId` | `ASSESSOR` | Remove item |

---

## 5. Regras de negócio

1. Um usuário pode criar múltiplos eventos (casamentos). O criador se torna automaticamente `OWNER` e um `EventMember` é criado; ele é o titular do evento (`owner_id`).
2. `OWNER` não pode ser removido via `/members`. Transferência de titularidade é uma ação explícita: atualiza `owner_id` e `event_members` juntos, de modo que o novo titular seja membro `OWNER`.
3. Para operações em subitens (locais, cronograma, membros), verificar que o usuário autenticado é membro do evento com papel suficiente.
4. O dashboard agrega dados de módulos externos via chamadas às interfaces públicas de `guests`, `budget` e `tasks`. Usar cache Redis (TTL 60s) para evitar recálculo a cada request.
5. `daysUntilWedding` é calculado em tempo real: dias entre a data de hoje no fuso configurado em `app.events.time-zone` (padrão `America/Sao_Paulo`) e `weddingDate`. Zero no dia; negativo indica que o casamento já ocorreu; `null` quando não há data.
6. Convite de membro: se o e-mail já tem conta, adiciona diretamente. Se não tem, registra o convite pendente (em uma versão posterior).
7. Um evento excluído remove em cascata, no banco, todos os subitens relacionados. O `EventDeletedEvent` cuida apenas dos efeitos externos ao banco (§7).
8. Um evento pode ter vários membros `OWNER`, e `event_members` é a fonte da autorização. `owner_id` indica o titular principal, que deve sempre ser um membro `OWNER` do evento.
9. Enquanto uma pessoa for titular de qualquer evento existente, sua conta não pode ser excluída: antes é preciso transferir a titularidade ou apagar o evento (`users.md` §5, ADR-008).

---

## 6. Autorização por papel

O helper `EventAuthorizationService` verifica se o usuário autenticado tem papel suficiente para o evento, a partir do papel registrado em `event_members`:

```
OWNER > ASSESSOR > COLLABORATOR
```

`VENDOR` fica fora da hierarquia: não satisfaz nenhum papel mínimo destas rotas (403 `INSUFFICIENT_ROLE`). Quem não é membro recebe 404 `EVENT_NOT_FOUND`, como se o evento não existisse.

Exemplo de uso em controller:
```java
eventAuthorizationService.requireRole(eventId, currentUserId, EventRole.ASSESSOR);
```

---

## 7. Eventos publicados

| Evento | Consumido por | Dados |
|--------|--------------|-------|
| `EventCreatedEvent` | `budget` (cria categorias padrão) | `eventId`, `ownerId` |
| `EventDeletedEvent` | `vendors` (apaga do storage os arquivos de contratos, `file_url`), `budget` (apaga do storage os comprovantes, `receipt_url`) | `eventId` |

As linhas dos módulos ligadas ao evento são apagadas pela cascata do banco; o `EventDeletedEvent` existe para os efeitos externos. Ele é publicado na transação da exclusão, antes do `DELETE`: um listener síncrono ainda encontra as linhas que a cascata apagará e lê delas o que precisa (as URLs, por exemplo). Efeitos fora do banco, como apagar arquivos do storage, só devem acontecer depois do commit.

---

## 8. Estrutura de pacotes

```
com.auxiliocasamento.events/
  api/
    EventController.java
    EventMemberController.java
    EventLocationController.java
    EventScheduleController.java
  application/
    EventService.java
    EventMemberService.java
    EventLocationService.java
    EventScheduleService.java
    EventDashboardService.java
    EventAuthorizationService.java
  domain/
    Event.java
    EventMember.java
    EventLocation.java
    EventScheduleItem.java
    EventRole.java          # enum: OWNER, ASSESSOR, COLLABORATOR, VENDOR
    LocationType.java       # enum: CEREMONY, RECEPTION, AFTER_PARTY, OTHER
  infrastructure/
    EventRepository.java
    EventMemberRepository.java
    EventLocationRepository.java
    EventScheduleItemRepository.java
  dto/
    CreateEventRequest.java
    UpdateEventRequest.java
    EventResponse.java
    EventMemberRequest.java
    EventMemberResponse.java
    EventLocationRequest.java
    EventLocationResponse.java
    ScheduleItemRequest.java
    ScheduleItemResponse.java
    DashboardResponse.java
```

---

## 9. API pública (inter-módulo)

```java
// com.auxiliocasamento.events.EventPublicApi
public interface EventPublicApi {
    boolean isMember(UUID eventId, UUID userId);
    EventRole getRole(UUID eventId, UUID userId);
    Optional<LocalDate> getWeddingDate(UUID eventId);
}
```

O `events` também implementa a porta de titularidade declarada pelo `users` (`users.md` §11), que informa se uma pessoa é titular de algum evento.

---

## 10. Exceções de domínio

| Classe | Situação | HTTP |
|--------|----------|------|
| `EventNotFoundException` | Evento não encontrado, ou a pessoa não é membro dele (`EVENT_NOT_FOUND`) | 404 |
| `EventMemberNotFoundException` | Membro não encontrado | 404 |
| `InsufficientRoleException` | Papel insuficiente para a operação (`INSUFFICIENT_ROLE`) | 403 |
| `CannotRemoveOwnerException` | Tentativa de remover o owner | 409 |

---

## 11. Testes esperados

| Tipo | Cobertura mínima |
|------|-----------------|
| `EventServiceTest` | CRUD, autorização, regras de negócio |
| `EventDashboardServiceTest` | Agregação de métricas; mock de interfaces externas |
| `EventControllerIT` (integração, Compose) ou `EventControllerTest` (`@WebMvcTest`) | Contrato HTTP + autorização |
| Módulo (`ApplicationModules.verify()`) | Sem dependências circulares |
