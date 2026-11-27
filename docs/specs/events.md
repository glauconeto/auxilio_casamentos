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

### Migrações
- `V3__events.sql`
- `V4__event_members.sql`
- `V5__locations.sql`
- `V6__schedule_items.sql`

### Tabelas

```sql
CREATE TABLE events (
    id              UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    owner_id        UUID NOT NULL REFERENCES users(id),
    title           VARCHAR(255) NOT NULL,
    description     TEXT,
    wedding_date    DATE,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);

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

CREATE INDEX idx_events_owner ON events(owner_id);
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

### `UpdateEventRequest`
```java
record UpdateEventRequest(
    @Size(max = 255) String title,
    @Size(max = 1000) String description,
    LocalDate weddingDate
) {}
```

### `EventResponse`
```java
record EventResponse(
    UUID id,
    String title,
    String description,
    LocalDate weddingDate,
    int daysUntilWedding,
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

### Eventos

| Método | Path | Papel mínimo | Descrição |
|--------|------|-------------|-----------|
| `GET`    | `/events` | ✅ autenticado | Lista eventos do usuário |
| `POST`   | `/events` | ✅ autenticado | Cria novo evento |
| `GET`    | `/events/:id` | `COLLABORATOR` | Detalhe do evento |
| `PATCH`  | `/events/:id` | `OWNER` | Atualiza dados do evento |
| `DELETE` | `/events/:id` | `OWNER` | Remove evento |
| `GET`    | `/events/:id/dashboard` | `COLLABORATOR` | Métricas agregadas |

### Membros

| Método | Path | Papel mínimo | Descrição |
|--------|------|-------------|-----------|
| `GET`    | `/events/:id/members` | `COLLABORATOR` | Lista membros |
| `POST`   | `/events/:id/members` | `OWNER` | Convida membro por e-mail |
| `PATCH`  | `/events/:id/members/:userId` | `OWNER` | Altera papel |
| `DELETE` | `/events/:id/members/:userId` | `OWNER` | Remove membro |

### Locais

| Método | Path | Papel mínimo | Descrição |
|--------|------|-------------|-----------|
| `GET`    | `/events/:id/locations` | `COLLABORATOR` | Lista locais |
| `POST`   | `/events/:id/locations` | `ASSESSOR` | Adiciona local |
| `PATCH`  | `/events/:id/locations/:locId` | `ASSESSOR` | Atualiza local |
| `DELETE` | `/events/:id/locations/:locId` | `OWNER` | Remove local |

### Cronograma

| Método | Path | Papel mínimo | Descrição |
|--------|------|-------------|-----------|
| `GET`    | `/events/:id/schedule` | `COLLABORATOR` | Lista itens ordenados |
| `POST`   | `/events/:id/schedule` | `ASSESSOR` | Adiciona item |
| `PATCH`  | `/events/:id/schedule/:itemId` | `ASSESSOR` | Atualiza item |
| `DELETE` | `/events/:id/schedule/:itemId` | `ASSESSOR` | Remove item |

---

## 5. Regras de negócio

1. Um usuário pode criar múltiplos eventos (casamentos). O criador se torna automaticamente `OWNER` e um `EventMember` é criado.
2. `OWNER` não pode ser removido via `/members`. Transferência de ownership é uma ação explícita (a implementar).
3. Para operações em subitens (locais, cronograma, membros), verificar que o usuário autenticado é membro do evento com papel suficiente.
4. O dashboard agrega dados de módulos externos via chamadas às interfaces públicas de `guests`, `budget` e `tasks`. Usar cache Redis (TTL 60s) para evitar recálculo a cada request.
5. `daysUntilWedding` é calculado em tempo real. Negativo indica que o casamento já ocorreu.
6. Convite de membro: se o e-mail já tem conta, adiciona diretamente. Se não tem, registra o convite pendente (implementação futura — fase 2).
7. Um evento excluído remove em cascata todos os subitens relacionados.

---

## 6. Autorização por papel

O helper `EventAuthorizationService` verifica se o usuário autenticado tem papel suficiente para o evento:

```
OWNER > ASSESSOR > COLLABORATOR
```

Exemplo de uso em controller:
```java
eventAuthorizationService.requireRole(eventId, currentUserId, EventRole.ASSESSOR);
```

---

## 7. Eventos publicados

| Evento | Consumido por | Dados |
|--------|--------------|-------|
| `EventCreatedEvent` | `budget` (cria categorias padrão) | `eventId`, `ownerId` |
| `EventDeletedEvent` | `guests`, `registry`, `vendors`, `budget`, `tasks` | `eventId` |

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

---

## 10. Exceções de domínio

| Classe | Situação | HTTP |
|--------|----------|------|
| `EventNotFoundException` | Evento não encontrado | 404 |
| `EventMemberNotFoundException` | Membro não encontrado | 404 |
| `InsufficientRoleException` | Papel insuficiente para a operação | 403 |
| `CannotRemoveOwnerException` | Tentativa de remover o owner | 409 |
| `UserNotMemberException` | Usuário não é membro do evento | 403 |

---

## 11. Testes esperados

| Tipo | Cobertura mínima |
|------|-----------------|
| `EventServiceTest` | CRUD, autorização, regras de negócio |
| `EventDashboardServiceTest` | Agregação de métricas; mock de interfaces externas |
| `EventControllerIT` (`@WebMvcTest`) | Contrato HTTP + autorização |
| Módulo (`ApplicationModules.verify()`) | Sem dependências circulares |
