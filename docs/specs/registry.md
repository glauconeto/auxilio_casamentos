# Spec — Módulo `registry`

> Pacote: `com.auxiliocasamento.registry`
> Responsabilidade: lista de desejos/presentes do casal, reservas anônimas por convidados.

---

## 1. Responsabilidades

- CRUD de itens da lista de desejos por evento.
- Categorias de itens.
- Reserva anônima por convidados (sem revelar quem reservou até o casamento).
- Link público para visualização da lista.
- Gestão de status do item (disponível / reservado / comprado).

---

## 2. Modelo de dados

O módulo é dono das tabelas `registry_items`, `registry_reservations` e `registry_public_links`.

### Tabelas (rascunho)

```sql
CREATE TABLE registry_items (
    id              UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    event_id        UUID NOT NULL REFERENCES events(id) ON DELETE CASCADE,
    name            VARCHAR(255) NOT NULL,
    description     TEXT,
    url             VARCHAR(500),
    image_url       VARCHAR(500),
    price           DECIMAL(12,2),
    priority        VARCHAR(20) NOT NULL DEFAULT 'MEDIUM',  -- LOW | MEDIUM | HIGH
    status          VARCHAR(20) NOT NULL DEFAULT 'AVAILABLE', -- AVAILABLE | RESERVED | PURCHASED
    category        VARCHAR(100),
    sort_order      INT NOT NULL DEFAULT 0,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE registry_reservations (
    id              UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    item_id         UUID NOT NULL REFERENCES registry_items(id) ON DELETE CASCADE,
    reserver_name   VARCHAR(255),   -- nome anônimo fornecido pelo reservante
    reserver_email  VARCHAR(255),   -- e-mail anônimo (opcional)
    reveal_at       TIMESTAMPTZ,    -- quando revelar ao casal (null = nunca / configurável)
    reserved_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (item_id)   -- um item só pode ter uma reserva ativa
);

CREATE TABLE registry_public_links (
    id          UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    event_id    UUID NOT NULL REFERENCES events(id) ON DELETE CASCADE,
    token       VARCHAR(64) NOT NULL UNIQUE,
    expires_at  TIMESTAMPTZ,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (event_id)   -- um link público por evento
);

CREATE INDEX idx_registry_items_event ON registry_items(event_id);
CREATE INDEX idx_registry_public_token ON registry_public_links(token);
```

### Efeitos de exclusão

- Excluir o evento apaga seus itens, reservas e link público (cascata no banco).
- Excluir um item apaga sua reserva.
- O módulo **não consome** `EventDeletedEvent`: não há efeito externo ao banco a tratar.

---

## 3. DTOs

### `CreateRegistryItemRequest`
```java
record CreateRegistryItemRequest(
    @NotBlank @Size(max = 255) String name,
    @Size(max = 2000) String description,
    @Size(max = 500) String url,
    @Size(max = 500) String imageUrl,
    @DecimalMin("0.01") BigDecimal price,
    ItemPriority priority,
    @Size(max = 100) String category,
    int sortOrder
) {}
```

### `UpdateRegistryItemRequest`
```java
record UpdateRegistryItemRequest(
    @Size(max = 255) String name,
    @Size(max = 2000) String description,
    @Size(max = 500) String url,
    @Size(max = 500) String imageUrl,
    BigDecimal price,
    ItemPriority priority,
    ItemStatus status,
    @Size(max = 100) String category,
    Integer sortOrder
) {}
```

### `RegistryItemResponse`
```java
record RegistryItemResponse(
    UUID id,
    String name,
    String description,
    String url,
    String imageUrl,
    BigDecimal price,
    ItemPriority priority,
    ItemStatus status,
    String category,
    int sortOrder,
    ReservationResponse reservation,  // null se AVAILABLE; dados parciais se RESERVED
    Instant createdAt
) {}
// reservation: { reserver_name, reserved_at } — email oculto para o casal até reveal_at
```

### `ReserveItemRequest` (público, anônimo)
```java
record ReserveItemRequest(
    @NotBlank @Size(max = 255) String reserverName,
    @Email @Size(max = 255) String reserverEmail
) {}
```

### `PublicRegistryItemResponse` (versão pública — sem dados internos)
```java
record PublicRegistryItemResponse(
    UUID id,
    String name,
    String description,
    String url,
    String imageUrl,
    BigDecimal price,
    ItemPriority priority,
    ItemStatus status,   // AVAILABLE ou RESERVED (nunca exibe quem reservou)
    String category
) {}
```

---

## 4. Endpoints

Base: `/api/v1`

### Autenticados (casal/assessor)

| Método | Path | Papel mínimo | Descrição |
|--------|------|-------------|-----------|
| `GET`    | `/events/:id/registry` | `COLLABORATOR` | Lista os itens, com reservas (paginado) |
| `POST`   | `/events/:id/registry` | `OWNER` | Cria item |
| `PATCH`  | `/events/:id/registry/:itemId` | `OWNER` | Atualiza item |
| `DELETE` | `/events/:id/registry/:itemId` | `OWNER` | Remove item |
| `POST`   | `/events/:id/registry/public-link` | `OWNER` | Gera/renova link público |
| `DELETE` | `/events/:id/registry/public-link` | `OWNER` | Revoga link público |

### Públicos (convidados, sem autenticação)

| Método | Path | Descrição |
|--------|------|-----------|
| `GET`  | `/registry/public/:token` | Lista itens públicos da lista (paginado) |
| `POST` | `/registry/public/:token/items/:itemId/reserve` | Reserva um item anonimamente |
| `DELETE` | `/registry/public/:token/items/:itemId/reserve` | Cancela reserva (por nome+email) |

#### Parâmetros de filtro em `GET /events/:id/registry`
Paginação conforme `api.md` §4.

```
?status=AVAILABLE|RESERVED|PURCHASED
&priority=LOW|MEDIUM|HIGH
&category=
&sort=sortOrder,asc | price,desc | name,asc
```

---

## 5. Regras de negócio

1. **Reserva anônima**: o casal vê que o item foi reservado e o nome do reservante. O e-mail fica oculto até `reveal_at` (padrão: data do casamento). Configurável por evento.
2. **Item já reservado**: tentativa de segunda reserva retorna 409 (`ITEM_ALREADY_RESERVED`).
3. **Cancelamento de reserva**: convidado pode cancelar fornecendo o mesmo `reserverName` + `reserverEmail` usados na reserva (validação simples, sem autenticação).
4. **Link público**: token UUID v4 gerado pelo sistema. Expira opcionalmente (data configurável pelo casal). Revogado ao deletar.
5. **Status `PURCHASED`**: setado manualmente pelo casal; não há integração de pagamento na v1.
6. **Sort order**: itens com `sortOrder` igual são ordenados por `name` como desempate.
7. Rate limiting: `POST /registry/public/:token/items/:itemId/reserve` — 10 req/min por IP.

---

## 6. API pública (inter-módulo)

Nenhuma interface pública necessária na v1 (o módulo `events` não precisa de dados de registry para o dashboard básico). Pode ser adicionada futuramente para incluir métricas de presentes no dashboard.

---

## 7. Estrutura de pacotes

```
com.auxiliocasamento.registry/
  api/
    RegistryController.java
    PublicRegistryController.java
  application/
    RegistryService.java
    RegistryPublicLinkService.java
    ReservationService.java
  domain/
    RegistryItem.java
    RegistryReservation.java
    RegistryPublicLink.java
    ItemPriority.java     # enum: LOW, MEDIUM, HIGH
    ItemStatus.java       # enum: AVAILABLE, RESERVED, PURCHASED
  infrastructure/
    RegistryItemRepository.java
    RegistryReservationRepository.java
    RegistryPublicLinkRepository.java
  dto/
    CreateRegistryItemRequest.java
    UpdateRegistryItemRequest.java
    RegistryItemResponse.java
    ReservationResponse.java
    ReserveItemRequest.java
    PublicRegistryItemResponse.java
```

---

## 8. Exceções de domínio

| Classe | Situação | HTTP |
|--------|----------|------|
| `RegistryItemNotFoundException` | Item não encontrado | 404 |
| `ItemAlreadyReservedException` | Item já tem reserva ativa | 409 |
| `InvalidPublicTokenException` | Token inválido ou expirado | 404 |
| `ReservationNotFoundException` | Cancelamento sem reserva correspondente | 404 |

---

## 9. Testes esperados

| Tipo | Cobertura mínima |
|------|-----------------|
| `RegistryServiceTest` | CRUD, ordenação, mudança de status |
| `ReservationServiceTest` | Reserva, cancelamento, anonimato, conflito |
| `PublicRegistryControllerIT` | Endpoints públicos + rate limiting |
| `RegistryControllerIT` | Endpoints autenticados + autorização |
| Módulo | `ApplicationModules.verify()` |
