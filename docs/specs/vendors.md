# Spec — Módulo `vendors`

> Pacote: `com.auxiliocasamento.vendors`
> Responsabilidade: fornecedores contratados para o evento, contratos e pagamentos vinculados.

---

## 1. Responsabilidades

- CRUD de fornecedores por evento (buffet, decoração, foto/vídeo, música, etc.).
- Contratos vinculados a fornecedores (valor, datas, status).
- Visibilidade de pagamentos ao fornecedor (view limitada — acesso via papel `VENDOR`).

---

## 2. Modelo de dados

O módulo é dono das tabelas `vendors` e `vendor_contracts`.

### Tabelas (rascunho)

```sql
CREATE TABLE vendors (
    id          UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    event_id    UUID NOT NULL REFERENCES events(id) ON DELETE CASCADE,
    name        VARCHAR(255) NOT NULL,
    category    VARCHAR(100) NOT NULL,  -- ex.: BUFFET, DECORATION, PHOTO_VIDEO, MUSIC, VENUE, OTHER
    contact     VARCHAR(255),           -- telefone ou e-mail de contato
    website     VARCHAR(500),
    notes       TEXT,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE vendor_contracts (
    id              UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    vendor_id       UUID NOT NULL REFERENCES vendors(id) ON DELETE CASCADE,
    description     VARCHAR(500) NOT NULL,
    total_amount    DECIMAL(12,2) NOT NULL,
    signed_at       DATE,
    service_date    DATE,
    due_date        DATE,
    status          VARCHAR(30) NOT NULL DEFAULT 'DRAFT',  -- DRAFT | ACTIVE | COMPLETED | CANCELLED
    file_url        VARCHAR(500),    -- URL do contrato digitalizado (storage)
    notes           TEXT,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_vendors_event ON vendors(event_id);
CREATE INDEX idx_vendor_contracts_vendor ON vendor_contracts(vendor_id);
```

### Efeitos de exclusão

- Excluir o evento apaga seus fornecedores e contratos (cascata no banco). Os arquivos dos contratos no storage são apagados pelo consumo de `EventDeletedEvent` (§6).
- Excluir um fornecedor apaga seus contratos; despesas vinculadas permanecem, sem fornecedor (ver `budget.md`).

### Categorias de fornecedor (`VendorCategory` enum)
`BUFFET`, `DECORATION`, `PHOTO_VIDEO`, `MUSIC`, `VENUE`, `WEDDING_DRESS`, `SUIT`, `FLOWERS`, `CAKE`, `TRANSPORTATION`, `HONEYMOON`, `BEAUTY`, `INVITATIONS`, `MC`, `OTHER`

### Status do contrato (`ContractStatus` enum)
- `DRAFT` — em negociação
- `ACTIVE` — assinado e vigente
- `COMPLETED` — serviço entregue
- `CANCELLED` — cancelado

---

## 3. DTOs

### `CreateVendorRequest`
```java
record CreateVendorRequest(
    @NotBlank @Size(max = 255) String name,
    @NotNull VendorCategory category,
    @Size(max = 255) String contact,
    @Size(max = 500) String website,
    @Size(max = 2000) String notes
) {}
```

### `UpdateVendorRequest`
```java
record UpdateVendorRequest(
    @Size(max = 255) String name,
    VendorCategory category,
    @Size(max = 255) String contact,
    @Size(max = 500) String website,
    @Size(max = 2000) String notes
) {}
```

### `VendorResponse`
```java
record VendorResponse(
    UUID id,
    String name,
    VendorCategory category,
    String contact,
    String website,
    String notes,
    List<ContractSummaryResponse> contracts,
    Instant createdAt
) {}
```

### `CreateContractRequest`
```java
record CreateContractRequest(
    @NotBlank @Size(max = 500) String description,
    @NotNull @DecimalMin("0.01") BigDecimal totalAmount,
    LocalDate signedAt,
    LocalDate serviceDate,
    LocalDate dueDate,
    @Size(max = 500) String fileUrl,
    @Size(max = 2000) String notes
) {}
```

### `UpdateContractRequest`
```java
record UpdateContractRequest(
    @Size(max = 500) String description,
    @DecimalMin("0.01") BigDecimal totalAmount,
    LocalDate signedAt,
    LocalDate serviceDate,
    LocalDate dueDate,
    ContractStatus status,
    @Size(max = 500) String fileUrl,
    @Size(max = 2000) String notes
) {}
```

### `ContractResponse`
```java
record ContractResponse(
    UUID id,
    UUID vendorId,
    String vendorName,
    String description,
    BigDecimal totalAmount,
    LocalDate signedAt,
    LocalDate serviceDate,
    LocalDate dueDate,
    ContractStatus status,
    String fileUrl,
    String notes,
    Instant createdAt
) {}
```

---

## 4. Endpoints

Base: `/api/v1`

### Fornecedores

| Método | Path | Papel mínimo | Descrição |
|--------|------|-------------|-----------|
| `GET`    | `/events/:id/vendors` | `COLLABORATOR` | Lista fornecedores do evento (paginado) |
| `POST`   | `/events/:id/vendors` | `ASSESSOR` | Cadastra fornecedor |
| `GET`    | `/events/:id/vendors/:vendorId` | `COLLABORATOR` | Detalhe do fornecedor |
| `PATCH`  | `/events/:id/vendors/:vendorId` | `ASSESSOR` | Atualiza fornecedor |
| `DELETE` | `/events/:id/vendors/:vendorId` | `OWNER` | Remove fornecedor |

#### Parâmetros de filtro em `GET /events/:id/vendors`
Paginação conforme `api.md` §4.

```
?category=BUFFET|DECORATION|...
&sort=name,asc
```

### Contratos

| Método | Path | Papel mínimo | Descrição |
|--------|------|-------------|-----------|
| `GET`    | `/vendors/:vendorId/contracts` | `COLLABORATOR` | Lista contratos do fornecedor (array) |
| `POST`   | `/vendors/:vendorId/contracts` | `ASSESSOR` | Cria contrato |
| `GET`    | `/vendors/:vendorId/contracts/:contractId` | `COLLABORATOR` | Detalhe do contrato |
| `PATCH`  | `/vendors/:vendorId/contracts/:contractId` | `ASSESSOR` | Atualiza contrato |
| `DELETE` | `/vendors/:vendorId/contracts/:contractId` | `OWNER` | Remove contrato |

---

## 5. Regras de negócio

1. Um fornecedor pertence a um evento. Não é compartilhado entre eventos.
2. Um fornecedor pode ter múltiplos contratos (ex.: contrato parcial + aditivo).
3. Contrato com `status = ACTIVE` não pode ser deletado — deve ser cancelado primeiro.
4. `fileUrl` aponta para um arquivo no storage. O upload do arquivo é responsabilidade do módulo `shared` (interface de storage, `shared.md` §4).
5. `dueDate` próxima (≤ 7 dias) gera um alerta no dashboard.
6. Ao deletar um fornecedor, contratos vinculados são removidos em cascata (soft-delete a considerar posteriormente).
7. Acesso por papel `VENDOR`: um usuário com papel `VENDOR` no evento pode ver apenas os fornecedores e contratos vinculados ao seu cadastro. Esse acesso é posterior à v1 — na v1, apenas `OWNER/ASSESSOR/COLLABORATOR` acessam.

---

## 6. API pública (inter-módulo)

```java
// com.auxiliocasamento.vendors.VendorPublicApi
public interface VendorPublicApi {
    Optional<VendorData> findById(UUID vendorId);
    List<ContractData> findContractsDueSoon(UUID eventId, int daysAhead);
}
```

Consumida pelo módulo `budget` (vincular despesa a fornecedor) e `events` (alertas de pagamento no dashboard).

### Eventos consumidos

| Evento | Publicado por | Ação |
|--------|--------------|------|
| `EventDeletedEvent` | `events` | Apaga do storage os arquivos referenciados por `file_url` nos contratos dos fornecedores do evento |

A cascata do banco apaga as linhas; o consumo do evento cuida só dos arquivos. As URLs somem com a cascata: o evento precisa ser tratado antes do `DELETE` ou carregar o necessário.

---

## 7. Estrutura de pacotes

```
com.auxiliocasamento.vendors/
  api/
    VendorController.java
    ContractController.java
  application/
    VendorService.java
    ContractService.java
    EventDeletedEventListener.java
  domain/
    Vendor.java
    VendorContract.java
    VendorCategory.java    # enum
    ContractStatus.java    # enum
  infrastructure/
    VendorRepository.java
    VendorContractRepository.java
  dto/
    CreateVendorRequest.java
    UpdateVendorRequest.java
    VendorResponse.java
    ContractSummaryResponse.java
    CreateContractRequest.java
    UpdateContractRequest.java
    ContractResponse.java
```

---

## 8. Exceções de domínio

| Classe | Situação | HTTP |
|--------|----------|------|
| `VendorNotFoundException` | Fornecedor não encontrado | 404 |
| `ContractNotFoundException` | Contrato não encontrado | 404 |
| `CannotDeleteActiveContractException` | Deletar contrato ativo | 409 |

---

## 9. Testes esperados

| Tipo | Cobertura mínima |
|------|-----------------|
| `VendorServiceTest` | CRUD, filtros |
| `ContractServiceTest` | CRUD, regra de deleção de contrato ativo |
| `EventDeletedEventListenerTest` | Remoção dos arquivos de contratos na exclusão do evento |
| `VendorControllerIT` | Contrato HTTP + autorização |
| Módulo | `ApplicationModules.verify()` |
