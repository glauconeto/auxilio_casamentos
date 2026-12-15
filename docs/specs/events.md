# Spec — Módulo `events`

> Pacote: `com.auxiliocasamento.events`
> Responsabilidade: casamento/evento, membros e papéis, locais, cronograma do dia, dashboard de métricas agregadas.

---

## 1. Responsabilidades

- CRUD de eventos (casamentos).
- Membros do evento (`EventMember`): o casal, com convite por link e saída do próprio evento.
- Locais do evento (cerimônia, recepção, etc.).
- Cronograma do dia (itens de timeline).
- Dashboard com métricas agregadas em tempo real.
- Autorização por participação no evento e por titularidade.

---

## 2. Modelo de dados

O módulo é dono das tabelas `events`, `event_members`, `event_invites`, `event_locations` e `event_schedule_items`.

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

Efeitos de remoção: apagar um evento apaga em cascata seus membros, convite pendente, locais e itens de cronograma (as tabelas de outros módulos declaram a própria regra na spec do módulo). Apagar um usuário é recusado pelo banco enquanto ele for `owner_id` de algum evento; quando permitido, suas participações em `event_members` saem em cascata.

### Demais tabelas (rascunho de DDL)

```sql
CREATE TABLE event_members (
    id          UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    event_id    UUID NOT NULL REFERENCES events(id) ON DELETE CASCADE,
    user_id     UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    role        VARCHAR(50) NOT NULL CHECK (role = 'OWNER'),   -- papel único no MVP (ADR-010)
    joined_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (event_id, user_id)
);

-- No máximo um convite pendente por evento; o token só existe como hash.
CREATE TABLE event_invites (
    id          UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    event_id    UUID NOT NULL UNIQUE REFERENCES events(id) ON DELETE CASCADE,
    token_hash  VARCHAR(64) NOT NULL UNIQUE,   -- SHA-256 em hexadecimal
    created_by  UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    expires_at  TIMESTAMPTZ NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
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

### `EventInviteResponse`
```java
record EventInviteResponse(
    String token,        // opaco; exibido só nesta resposta
    Instant expiresAt
) {}
```

### `InvitePreviewResponse`
```java
record InvitePreviewResponse(
    String eventTitle,
    LocalDate weddingDate,   // null quando não há data
    String invitedBy,        // nome de quem gerou o convite
    Instant expiresAt
) {}
```

### `EventMemberResponse`
```java
record EventMemberResponse(
    UUID userId,
    String name,
    String avatarUrl,    // null quando não há avatar
    boolean owner,       // true só para o titular (owner_id)
    Instant joinedAt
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

Coluna **Acesso**: *autenticado* = qualquer conta; *membro* = participação em `event_members`; *titular* = `owner_id` do evento.

| Método | Path | Acesso | Descrição |
|--------|------|--------|-----------|
| `GET`    | `/events` | autenticado | Lista eventos do usuário *(paginado)* |
| `POST`   | `/events` | autenticado | Cria novo evento |
| `GET`    | `/events/:id` | membro | Detalhe do evento |
| `PATCH`  | `/events/:id` | membro | Atualiza dados do evento |
| `DELETE` | `/events/:id` | titular | Remove evento |
| `GET`    | `/events/:id/dashboard` | membro | Métricas agregadas |

- `GET /events` lista os eventos de que a pessoa do token é membro, inclusive os em que entrou por convite. `sort` aceita `title`, `weddingDate` e `createdAt`; a ordem padrão é `createdAt,desc`, com desempate por `id`. Eventos sem `weddingDate` ficam no fim nas duas direções.
- `POST /events` responde 201 com o `EventResponse`. Access token válido de conta que não existe mais responde 401 `INVALID_TOKEN` e nada é criado.
- `PATCH /events/:id` responde 200 com o `EventResponse`; `DELETE /events/:id` responde 204.
- Em toda rota com `:id`: evento inexistente ou de que a pessoa não é membro responde 404 `EVENT_NOT_FOUND`, com o mesmo corpo nos dois casos; membro que não é titular, em rota de titular, responde 403 `NOT_EVENT_OWNER`; `:id` que não é UUID responde 400 `MALFORMED_REQUEST`.

### Membros e convites

| Método | Path | Acesso | Descrição |
|--------|------|--------|-----------|
| `GET`    | `/events/:id/members` | membro | Lista membros *(array)* |
| `DELETE` | `/events/:id/members/me` | membro | Sai do evento |
| `POST`   | `/events/:id/invites` | membro | Gera o convite (link) |
| `DELETE` | `/events/:id/invites` | membro | Revoga o convite pendente |
| `GET`    | `/invites/:token` | autenticado | Prévia do convite |
| `POST`   | `/invites/:token/accept` | autenticado | Aceita o convite |

- `GET /events/:id/members` responde 200 com `EventMemberResponse` em ordem de entrada (`joinedAt`), sem e-mail; nome e avatar vêm da `UserPublicApi` do `users`.
- `DELETE /events/:id/members/me` responde 204; o membro único recebe 409 `LAST_MEMBER` e nada muda (§5, regra 2).
- `POST /events/:id/invites` responde 201 com `EventInviteResponse`; evento com dois membros responde 409 `EVENT_FULL` e não cria convite. `DELETE /events/:id/invites` responde 204, haja ou não convite pendente.
- `GET /invites/:token` responde 200 com `InvitePreviewResponse` e não altera nada. `POST /invites/:token/accept` responde 200 com o `EventResponse`. Nas duas, token inexistente, vencido, revogado, substituído ou já usado responde 404 `INVITE_NOT_FOUND`. No aceite, quem já é membro (inclusive quem gerou) recebe 409 `ALREADY_MEMBER` e o convite continua valendo; evento com dois membros responde 409 `EVENT_FULL`; access token válido de conta que não existe mais responde 401 `INVALID_TOKEN`, sem que ninguém entre no evento e com o convite ainda valendo.

### Locais

| Método | Path | Acesso | Descrição |
|--------|------|--------|-----------|
| `GET`    | `/events/:id/locations` | membro | Lista locais *(array)* |
| `POST`   | `/events/:id/locations` | membro | Adiciona local |
| `PATCH`  | `/events/:id/locations/:locId` | membro | Atualiza local |
| `DELETE` | `/events/:id/locations/:locId` | membro | Remove local |

### Cronograma

| Método | Path | Acesso | Descrição |
|--------|------|--------|-----------|
| `GET`    | `/events/:id/schedule` | membro | Lista itens ordenados *(array)* |
| `POST`   | `/events/:id/schedule` | membro | Adiciona item |
| `PATCH`  | `/events/:id/schedule/:itemId` | membro | Atualiza item |
| `DELETE` | `/events/:id/schedule/:itemId` | membro | Remove item |

---

## 5. Regras de negócio

1. Um usuário pode criar múltiplos eventos (casamentos). O criador se torna automaticamente `OWNER` e um `EventMember` é criado; ele é o titular do evento (`owner_id`).
2. Ninguém remove outro membro: cada membro só sai do próprio evento. Se quem sai é o titular, `owner_id` passa ao outro membro na mesma transação; o membro único não sai (409 `LAST_MEMBER`) e, para deixar o evento, precisa apagá-lo.
3. Toda rota de um evento e de seus subitens exige que a pessoa seja membro; apagar o evento exige também que seja o titular (§6).
4. O dashboard agrega dados externos por portas declaradas no próprio `events` (`events.api`): `GuestMetricsQuery`, `BudgetMetricsQuery`, `TaskMetricsQuery` e `UpcomingTasksQuery`, implementadas respectivamente por `guests`, `budget` e `tasks`. A inversão evita dependência circular com o `guests`, que consome `EventPublicApi`. Usar cache Redis por evento (TTL 60s, `app.dashboard.cache-ttl-seconds`) para evitar recálculo a cada request. Sem implementação registrada para uma porta, o valor observável é neutro: zero em métricas e lista vazia em tarefas.
5. `daysUntilWedding` é calculado em tempo real: dias entre a data de hoje no fuso configurado em `app.events.time-zone` (padrão `America/Sao_Paulo`) e `weddingDate`. Zero no dia; negativo indica que o casamento já ocorreu; `null` quando não há data.
6. Convite: qualquer membro gera um link com token opaco (32 bytes aleatórios em base64url, 43 caracteres), guardado só como hash SHA-256 e válido por `app.events.invite-ttl-days` dias (padrão 7). Há no máximo um convite pendente por evento: gerar outro substitui o anterior; revogar o remove; o aceite o consome. Quem aceita vira membro `OWNER` sem ser titular. Prévia e aceite exigem login.
7. Um evento excluído remove em cascata, no banco, todos os subitens relacionados. O `EventDeletedEvent` cuida apenas dos efeitos externos ao banco (§7).
8. Membro do evento é alguém do casal: papel único `OWNER` e no máximo dois membros por evento (ADR-010). `event_members` é a fonte da autorização; `owner_id` indica o titular, que é sempre um dos membros.
9. Enquanto uma pessoa for titular de qualquer evento existente, sua conta não pode ser excluída: antes é preciso sair do evento, passando a titularidade ao outro membro, ou apagar o evento (`users.md` §5, ADR-008). A conta de quem é membro sem ser titular pode ser excluída, e sua participação sai em cascata.

---

## 6. Autorização

O `EventAuthorizationService` verifica a participação a partir de `event_members`. Não há hierarquia de papéis: todo membro tem o mesmo acesso, exceto apagar o evento, que é do titular.

- Quem não é membro recebe 404 `EVENT_NOT_FOUND`, como se o evento não existisse.
- Membro que não é titular, em rota de titular, recebe 403 `NOT_EVENT_OWNER`.

```java
eventAuthorizationService.requireMember(eventId, currentUserId);
eventAuthorizationService.requireOwner(eventId, currentUserId);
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
    EventInviteController.java
    EventLocationController.java
    EventScheduleController.java
  application/
    EventService.java
    EventMemberService.java
    EventInviteService.java
    EventLocationService.java
    EventScheduleService.java
    EventDashboardService.java
    EventAuthorizationService.java
  domain/
    Event.java
    EventMember.java
    EventLocation.java
    EventScheduleItem.java
    EventInvite.java
    EventRole.java          # enum: OWNER (papel único no MVP, ADR-010)
    LocationType.java       # enum: CEREMONY, RECEPTION, AFTER_PARTY, OTHER
  infrastructure/
    EventRepository.java
    EventMemberRepository.java
    EventInviteRepository.java
    EventLocationRepository.java
    EventScheduleItemRepository.java
  dto/
    CreateEventRequest.java
    UpdateEventRequest.java
    EventResponse.java
    EventMemberResponse.java
    EventInviteResponse.java
    InvitePreviewResponse.java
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
    Optional<LocalDate> getWeddingDate(UUID eventId);
}
```

O `events` também implementa a porta de titularidade declarada pelo `users` (`users.md` §11), que informa se uma pessoa é titular de algum evento.

Para o dashboard, o `events` **declara** as portas `GuestMetricsQuery`, `BudgetMetricsQuery`, `TaskMetricsQuery` e `UpcomingTasksQuery` (com seus tipos de dados) em `events.api`; os módulos `guests`, `budget` e `tasks` as implementam. Essa direção evita que o `events` dependa do `guests` (que consome `EventPublicApi`).

---

## 10. Exceções de domínio

| Classe | Situação | HTTP |
|--------|----------|------|
| `EventNotFoundException` | Evento não encontrado, ou a pessoa não é membro dele (`EVENT_NOT_FOUND`) | 404 |
| `NotEventOwnerException` | Membro que não é titular em rota de titular (`NOT_EVENT_OWNER`) | 403 |
| `InviteNotFoundException` | Convite inexistente, vencido, revogado, substituído ou já usado (`INVITE_NOT_FOUND`) | 404 |
| `AlreadyMemberException` | Aceite de quem já é membro (`ALREADY_MEMBER`) | 409 |
| `EventFullException` | Convite ou aceite em evento com dois membros (`EVENT_FULL`) | 409 |
| `LastMemberException` | Membro único tentando sair (`LAST_MEMBER`) | 409 |

---

## 11. Testes esperados

| Tipo | Cobertura mínima |
|------|-----------------|
| `EventServiceTest` | CRUD, autorização, regras de negócio |
| `EventDashboardServiceTest` | Agregação de métricas; mock de interfaces externas |
| `EventControllerIT` (integração, Compose) ou `EventControllerTest` (`@WebMvcTest`) | Contrato HTTP + autorização |
| Módulo (`ApplicationModules.verify()`) | Sem dependências circulares |
