# Spec — Módulo `guests`

> Pacote: `com.auxiliocasamento.guests`
> Responsabilidade: lista de convidados, grupos, RSVP, controle de envio de convites.

---

## 1. Responsabilidades

- CRUD de convidados por evento.
- Grupos/famílias de convidados.
- Importação via CSV/XLSX e exportação.
- Controle de status do convite (enviado / visualizado / respondido).
- RSVP: confirmação pública via link tokenizado.
- Métricas de convidados (para o dashboard do módulo `events`).

---

## 2. Modelo de dados

O módulo é dono das tabelas `guest_groups`, `guests` e `guest_rsvps`.

### Tabelas (rascunho)

```sql
CREATE TABLE guest_groups (
    id          UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    event_id    UUID NOT NULL REFERENCES events(id) ON DELETE CASCADE,
    name        VARCHAR(100) NOT NULL,   -- ex.: "Família Noiva", "Amigos"
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE guests (
    id                    UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    event_id              UUID NOT NULL REFERENCES events(id) ON DELETE CASCADE,
    group_id              UUID REFERENCES guest_groups(id) ON DELETE SET NULL,
    name                  VARCHAR(255) NOT NULL,
    email                 VARCHAR(255),
    phone                 VARCHAR(30),
    companions_allowed    INT NOT NULL DEFAULT 0,
    dietary_restrictions  TEXT,
    notes                 TEXT,
    invite_status         VARCHAR(30) NOT NULL DEFAULT 'PENDING',
    rsvp_token            VARCHAR(64) UNIQUE,
    rsvp_token_expires_at TIMESTAMPTZ,
    created_at            TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at            TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE guest_rsvps (
    id               UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    guest_id         UUID NOT NULL REFERENCES guests(id) ON DELETE CASCADE,
    attending        BOOLEAN NOT NULL,
    companions_count INT NOT NULL DEFAULT 0,
    notes            TEXT,
    responded_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (guest_id)   -- uma resposta por convidado (upsert)
);

CREATE INDEX idx_guests_event ON guests(event_id);
CREATE INDEX idx_guests_group ON guests(group_id);
CREATE INDEX idx_guests_rsvp_token ON guests(rsvp_token);
CREATE INDEX idx_guest_rsvps_guest ON guest_rsvps(guest_id);
```

### Efeitos de exclusão

- Excluir o evento apaga seus grupos, convidados e respostas de RSVP (cascata no banco).
- Excluir um grupo mantém os convidados, sem grupo.
- Excluir um convidado apaga sua resposta de RSVP.
- O módulo **não consome** `EventDeletedEvent`: não há efeito externo ao banco a tratar.

### `invite_status` (enum `InviteStatus`)
- `PENDING` — convite ainda não enviado
- `SENT` — convite enviado
- `VIEWED` — link de RSVP acessado
- `RESPONDED` — RSVP preenchido

---

## 3. DTOs

### `CreateGuestRequest`
```java
record CreateGuestRequest(
    @NotBlank @Size(max = 255) String name,
    @Email @Size(max = 255) String email,
    @Size(max = 30) String phone,
    UUID groupId,
    @Min(0) @Max(10) int companionsAllowed,
    @Size(max = 500) String dietaryRestrictions,
    @Size(max = 1000) String notes
) {}
```

### `UpdateGuestRequest`
```java
record UpdateGuestRequest(
    @Size(max = 255) String name,
    @Email @Size(max = 255) String email,
    @Size(max = 30) String phone,
    UUID groupId,
    @Min(0) @Max(10) Integer companionsAllowed,
    String dietaryRestrictions,
    String notes
) {}
```

### `GuestResponse`
```java
record GuestResponse(
    UUID id,
    String name,
    String email,
    String phone,
    GuestGroupResponse group,
    int companionsAllowed,
    String dietaryRestrictions,
    String notes,
    InviteStatus inviteStatus,
    RsvpResponse rsvp,         // null se não respondido
    Instant createdAt
) {}
```

### `RsvpResponse`
```java
record RsvpResponse(
    boolean attending,
    int companionsCount,
    String notes,
    Instant respondedAt
) {}
```

### `RsvpSubmitRequest` (público, sem auth)
```java
record RsvpSubmitRequest(
    @NotNull Boolean attending,
    @Min(0) int companionsCount,
    @Size(max = 1000) String notes
) {}
```

### `GuestImportResponse`
```java
record GuestImportResponse(
    int imported,
    int skipped,
    List<String> errors   // linhas com problema
) {}
```

### `GuestMetricsResponse` (usado pelo dashboard)
```java
record GuestMetricsResponse(
    int total,
    int confirmed,
    int declined,
    int pending,
    int totalSeats   // soma de confirmed + companions confirmados
) {}
```

---

## 4. Endpoints

Base: `/api/v1`

### Convidados

| Método | Path | Auth | Acesso | Descrição |
|--------|------|------|-------------|-----------|
| `GET`    | `/events/:id/guests` | ✅ | membro | Lista com filtros (paginado) |
| `POST`   | `/events/:id/guests` | ✅ | membro | Cadastra convidado |
| `GET`    | `/events/:id/guests/metrics` | ✅ | membro | Métricas agregadas |
| `POST`   | `/events/:id/guests/import` | ✅ | membro | Importa CSV/XLSX |
| `GET`    | `/events/:id/guests/export` | ✅ | membro | Exporta CSV |
| `PATCH`  | `/guests/:guestId` | ✅ | membro | Atualiza convidado |
| `DELETE` | `/guests/:guestId` | ✅ | membro | Remove convidado |
| `POST`   | `/guests/:guestId/invite` | ✅ | membro | Gera/envia link de RSVP |

### RSVP (público)

| Método | Path | Auth | Descrição |
|--------|------|------|-----------|
| `GET`  | `/rsvp/:token` | ❌ público | Dados do convidado para exibição no form |
| `POST` | `/rsvp/:token` | ❌ público | Submete RSVP |

### Grupos

| Método | Path | Auth | Acesso | Descrição |
|--------|------|------|-------------|-----------|
| `GET`    | `/events/:id/guest-groups` | ✅ | membro | Lista grupos (array) |
| `POST`   | `/events/:id/guest-groups` | ✅ | membro | Cria grupo |
| `PATCH`  | `/events/:id/guest-groups/:groupId` | ✅ | membro | Renomeia grupo |
| `DELETE` | `/events/:id/guest-groups/:groupId` | ✅ | membro | Remove grupo (desvincula convidados) |

#### Parâmetros de filtro em `GET /events/:id/guests`
Paginação conforme `api.md` §4.

```
?sort=name,asc
&groupId=
&inviteStatus=PENDING|SENT|VIEWED|RESPONDED
&attending=true|false
&search=   (nome ou e-mail, ILIKE)
```

---

## 5. Regras de negócio

1. **Token de RSVP**: gerado via `SecureRandom` (UUID v4 ou 32 bytes hex). Armazenado em texto plano (não é segredo crítico; serve apenas para identificar o convidado). Expiração configurável (padrão: data do casamento + 7 dias).
2. **RSVP**: upsert — convidado pode alterar a resposta enquanto o token for válido.
3. `companions_count` não pode exceder `companions_allowed` do convidado. Retornar 422 se exceder.
4. Ao submeter RSVP, `invite_status` passa para `RESPONDED` automaticamente.
5. Ao acessar o link de RSVP (`GET /rsvp/:token`), `invite_status` passa para `VIEWED` se ainda estava em `SENT`.
6. **Importação CSV**: colunas esperadas: `name,email,phone,group,companions_allowed,dietary_restrictions`. Linhas inválidas são puladas e retornadas em `errors`. O arquivo vai na parte `file` de um `multipart/form-data` e tem até 1 MB; os erros de envio seguem `shared.md` §2. Cada linha obedece aos limites do `CreateGuestRequest` (§3) e não pode conter o caractere nulo: a que os descumpre é inválida. O grupo é procurado pelo nome entre os do evento, sem diferenciar maiúsculas: se um só casar, é ele; se mais de um casar, vale o de grafia idêntica, desde que seja único; sem isso a linha é inválida (grupo ambíguo), assim como quando nenhum casa (grupo inexistente).
7. Rate limiting: `POST /rsvp/:token` — 5 req/min por IP.
8. RSVP público não requer autenticação, mas valida o token.

---

## 6. API pública (inter-módulo)

```java
// com.auxiliocasamento.guests.GuestPublicApi
public interface GuestPublicApi {
    GuestMetricsData getMetrics(UUID eventId);
}
```

É a API do próprio módulo. Para o dashboard, o `guests` implementa também a porta `GuestMetricsQuery`, declarada pelo `events` em `events.api` (feature `events-dashboard`): o `events` não depende do `guests`, evitando ciclo com o `EventPublicApi`.

---

## 7. Estrutura de pacotes

```
com.auxiliocasamento.guests/
  api/
    GuestController.java
    GuestGroupController.java
    RsvpController.java
  application/
    GuestService.java
    GuestGroupService.java
    RsvpService.java
    GuestImportService.java
    GuestExportService.java
  domain/
    Guest.java
    GuestGroup.java
    GuestRsvp.java
    InviteStatus.java     # enum
  infrastructure/
    GuestRepository.java
    GuestGroupRepository.java
    GuestRsvpRepository.java
  dto/
    CreateGuestRequest.java
    UpdateGuestRequest.java
    GuestResponse.java
    RsvpResponse.java
    RsvpSubmitRequest.java
    GuestImportResponse.java
    GuestMetricsResponse.java
    GuestGroupRequest.java
    GuestGroupResponse.java
```

---

## 8. Exceções de domínio

| Classe | Situação | HTTP |
|--------|----------|------|
| `GuestNotFoundException` | Convidado não encontrado | 404 |
| `InvalidRsvpTokenException` | Token inválido ou expirado | 401 |
| `CompanionsExceededException` | `companions_count > companions_allowed` | 422 |
| `GuestGroupNotFoundException` | Grupo não encontrado | 404 |

---

## 9. Testes esperados

| Tipo | Cobertura mínima |
|------|-----------------|
| `GuestServiceTest` | CRUD, importação, validações |
| `RsvpServiceTest` | Fluxo de RSVP; expiração de token; upsert |
| `GuestControllerIT` | Contrato HTTP + filtros de paginação |
| `RsvpControllerIT` | Endpoints públicos + rate limiting |
| Módulo | `ApplicationModules.verify()` |
