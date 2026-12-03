# Spec — Módulo `users`

> Pacote: `com.auxiliocasamento.users`
> Responsabilidade: contas de usuário, perfis, dados pessoais.

---

## 1. Responsabilidades

- Manter os dados de perfil dos usuários (nome, e-mail, foto).
- Reagir ao evento `UserRegisteredEvent` publicado pelo módulo `auth` para criar o registro `User`.
- Expor endpoints para leitura e atualização de perfil do usuário autenticado.
- Exclusão de conta (direito do titular — LGPD).

Este módulo **não** gerencia autenticação nem senhas — isso é responsabilidade do módulo `auth`.

---

## 2. Modelo de dados

A tabela `users` já é criada na migração `V1__init.sql`. Migrações adicionais (ex.: avatar, preferências) seguem o padrão `V{n}__users_*.sql`.

### Tabela `users` (referência)

Criada em `V1__init.sql` e estendida em `V2__auth_users.sql` (colunas `status` e `email_verified`).

```sql
CREATE TABLE users (
    id             UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    email          VARCHAR(255) NOT NULL UNIQUE,
    name           VARCHAR(255) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    status         VARCHAR(32)  NOT NULL DEFAULT 'ACTIVE',   -- ACTIVE | SUSPENDED | DELETED
    email_verified BOOLEAN      NOT NULL DEFAULT FALSE,      -- V2__auth_users.sql
    avatar_url     VARCHAR(500),                             -- pendente (V3)
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ NOT NULL DEFAULT now()
);
```

> `password_hash`, `status` e `email_verified` pertencem ao fluxo de autenticação (`auth`): o módulo `users` **não os utiliza em nenhuma operação de perfil** e **nunca os expõe em DTOs de perfil**. No registro (Etapa 3) o `UserRegisteredEventListener` persiste o hash vindo do `auth`, e `UserCredentials` (`users/api`) é a **única** projeção que o carrega — exclusivamente para o módulo `auth`.

### Entidade JPA

```java
// com.auxiliocasamento.users.domain.User
@Entity
@Table(name = "users")
public class User {
    @Id UUID id;
    String email;
    String name;
    String passwordHash;   // mapeado por ser coluna da tabela; nunca exposto (sem getter público de uso externo)
    String status;          // "ACTIVE"
    boolean emailVerified;
    OffsetDateTime createdAt;
    OffsetDateTime updatedAt;
    // avatarUrl: pendente, será adicionado em V3
}
```

> **Estado atual**: implementado em `com.auxiliocasamento.users.domain.User` (etapas 1-2), incluindo `status`/`email_verified`. Diferente do previsto inicialmente, `passwordHash` **é mapeado** — a coluna vive na tabela `users` e não há como mapear a entidade sem ela; a regra de domínio passa a ser: o módulo `users` não utiliza `passwordHash` em nenhuma lógica nem o expõe em DTOs.

---

## 3. DTOs

### `UpdateProfileRequest`
```java
record UpdateProfileRequest(
    @Size(min = 2, max = 150) String name,
    @Size(max = 500) String avatarUrl   // URL HTTPS; null explícito remove o avatar
) {}
```

Como a rota é `PATCH`, ambos os campos podem ser omitidos para preservar o valor atual. `name`, quando enviado, não pode ser `null` nem blank. `avatarUrl` omitido preserva o avatar; `avatarUrl: null` remove-o; uma string deve ser URL HTTPS válida. A implementação deve distinguir campo omitido de `null` explícito para ambos os campos; Bean Validation aplicada diretamente a um record comum não basta para expressar essa diferença.

### `UserResponse`
```java
record UserResponse(
    UUID id,
    String email,
    String name,
    String status,          // "ACTIVE"
    boolean emailVerified
) {}
```

> **Estado atual**: formato implementado em `com.auxiliocasamento.users.dto.UserResponse` (etapas 1-2). O payload previsto na visão de produto (`avatarUrl`, `createdAt`) será acrescentado em V3 junto com a coluna `avatar_url` — adição retrocompatível.
>
> **Proibido** incluir `passwordHash` (nunca) e, em respostas de perfil público, o e-mail (ver `GET /users/:id`).

### `RegisterRequest`
```java
record RegisterRequest(
    @NotBlank @Email @Size(max = 255) String email,
    @NotBlank @Size(min = 2, max = 255) String name,
    @NotBlank @Size(min = 8, max = 128) String password
) {}
```

> **Estado atual**: o DTO de registro vive em `com.auxiliocasamento.auth.dto`, pois registro é responsabilidade do `auth`. Esse exemplo permanece aqui apenas como referência histórica do contrato de entrada.

### `DeleteAccountRequest`
```java
record DeleteAccountRequest(
    @NotBlank String password   // confirmação antes de deletar
) {}
```

---

## 4. Endpoints

Base: `/api/v1/users`

| Método | Path | Auth | Descrição |
|--------|------|------|-----------|
| `GET`    | `/users/me` | ✅ Bearer | Perfil do usuário autenticado |
| `PATCH`  | `/users/me` | ✅ Bearer | Atualiza nome/avatar |
| `DELETE` | `/users/me` | ✅ Bearer | Exclui conta (LGPD) |
| `GET`    | `/users/:id` | ✅ Bearer | Perfil público de outro usuário (restrito) |

### `GET /users/me`
- **200 OK**: `UserResponse`

### `PATCH /users/me`
- **Body**: `UpdateProfileRequest`
- **200 OK**: `UserResponse` atualizado
- **422**: validação
- Campo ausente preserva o valor atual; `avatarUrl: null` remove o avatar; `name: null` é inválido.

### `DELETE /users/me`
- **Body**: `DeleteAccountRequest` (confirmação de senha)
- **204 No Content**
- **401**: senha incorreta
- Cascata: eventos do usuário permanecem mas `owner_id` pode ser transferido ou o evento arquivado — definir política na spec `events`.

### `GET /users/:id`
- Retorna apenas `name` e `avatarUrl` (sem e-mail). Usado para exibir colaboradores em um evento.
- **200 OK**: `{ id, name, avatarUrl }`
- **404**: usuário não encontrado

---

## 5. Regras de negócio

1. O `User` é criado ao consumir o evento `UserRegisteredEvent` do módulo `auth`. Nunca criar `User` diretamente fora desse fluxo.
   > **Implementado (Etapa 3)**: `UserService.register()` foi removido; `UserRegisteredEventListener` (`users/application`) recebe o evento e persiste a linha com `saveAndFlush` na mesma transação do registro. O `auth` faz a pré-checagem de unicidade e trata a corrida de e-mail (constraint UNIQUE → 409).
2. E-mail é imutável após o cadastro (mudança de e-mail é feature futura que exige revalidação).
3. Antes de excluir a conta, verificar que o usuário não é o único `OWNER` de algum evento ativo. Se for, impedir a exclusão ou exigir transferência de ownership.
4. `avatarUrl`, quando informado como string, deve ser uma URL válida (HTTPS); `null` explícito remove o avatar e campo ausente preserva o valor. Upload de arquivo é responsabilidade do módulo `shared` (storage).
5. `updatedAt` é atualizado automaticamente em qualquer PATCH.
6. `passwordHash`, `status` e `emailVerified` nunca são lidos, escritos ou expostos por este módulo fora do fluxo de registro/`auth`.

---

## 6. Eventos consumidos

| Evento | Publicado por | Ação |
|--------|--------------|------|
| `UserRegisteredEvent` | `auth` | Cria o registro `User` no banco (`UserRegisteredEventListener`, Etapa 3) |

> **Nota (Etapa 3)**: a **classe** do evento vive em `users/api` (módulo dono do agregado), mas quem **publica** é o `auth`. Se fosse declarada em `auth`, o listener aqui criaria a dependência inversa `users → auth` e o Spring Modulith reprovaria o ciclo com `auth → users` (leitura de credenciais) — ver `auth.md` §11.

---

## 7. Eventos publicados

| Evento | Consumido por | Dados |
|--------|--------------|-------|
| `UserDeletedEvent` | `events`, `tasks`, `notifications` | `userId` |

---

## 8. Estrutura de pacotes

```
com.auxiliocasamento.users/
  api/
    package-info.java              # @NamedInterface — expõe o pacote (Etapa 3; ver nota)
    UserController.java            # pendente
    UserAuthApi.java               # feito (Etapa 3) — API consumida pelo auth
    UserRegisteredEvent.java       # feito (Etapa 3) — declarado aqui, publicado pelo auth
    UserCredentials.java           # feito (Etapa 3) — id/nome/e-mail/hash/active p/ login
    UserSummary.java               # feito (Etapa 3) — identidade p/ /auth/me e refresh
  application/
    UserService.java               # atual → implementa UserAuthApi (Etapa 3); register() removido
    UserRegisteredEventListener.java  # feito (Etapa 3)
    UserNotFoundException.java         # atual
  domain/
    User.java
    UserRepository.java            # atual: repository no pacote domain
  infrastructure/                  # vazio hoje
  dto/
    UpdateProfileRequest.java      # pendente
    UserResponse.java
    DeleteAccountRequest.java      # pendente
```

> **Desvios em relação ao alvo**:
> - `UserRepository` está em `domain/` (não em `infrastructure/`). Mantido assim: com Spring Data, a interface do repositório é considerada parte da abstração de persistência do domínio.
> - `EmailAlreadyInUseException` e `UserNotFoundException` estavam em `application/`; na Etapa 3 a primeira **migrou para `auth/application`** (quem verifica a unicidade é o `auth`) e a segunda permanece aqui (uso futuro do `UserController`).
> - `RegisterRequest` **migrou para `auth/dto`** na Etapa 3 — registro é responsabilidade do `auth` (ver §1).
> - **Nota (Etapa 3)**: `users/api` leva `@NamedInterface` no `package-info.java` — módulos *fechados* do Spring Modulith só expõem por padrão os tipos do pacote raiz; sem a anotação, o `auth` seria reprovado no `ApplicationModules.verify()` ao consumir `UserAuthApi`/`UserRegisteredEvent` ("depend on non-exposed type").

---

## 9. Exceções de domínio

| Classe | Situação | HTTP |
|--------|----------|------|
| `UserNotFoundException` | Usuário não encontrado | 404 |
| `EmailAlreadyInUseException` | E-mail já cadastrado — **migrou para `auth/application`** na Etapa 3 (o `auth` pré-verifica a unicidade no registro) | 409 |
| `CannotDeleteLastOwnerException` | Único owner de evento ativo | 409 |

---

## 10. Testes esperados

| Tipo | Cobertura mínima |
|------|-----------------|
| `UserServiceTest` (unitário) | Atualização de perfil, exclusão (happy path + restrições) — **pendente** (operações de perfil vêm com o `UserController`) |
| `UserRegisteredEventListenerTest` ✅ Etapa 3 (2 casos, unitário) | Criação de `User` a partir do evento (campos + status ACTIVE) e propagação da violação de unicidade para o publicador |
| `AuthServiceIT` (compose) ✅ Etapa 3 | Fluxo ponta a ponta do registro via evento (o `users` é exercitado pelo `auth`) |
| `UserControllerIT` (integração com API e PostgreSQL/Compose) | Contrato HTTP e persistência do perfil — **pendente**; casos rastreados em `docs/features/users-profile.md` |
| Módulo (`ApplicationModules.verify()`) | Sem dependências circulares |

---

## 11. Dependências inter-módulo

- **Consome evento de**: `auth` (`UserRegisteredEvent` — classe declarada em `users/api`, ver §6)
- **Publica evento para**: `events`, `tasks`, `notifications` (`UserDeletedEvent`)
- **API pública**:
  - `UserAuthApi` (`users/api`, Etapa 3) — credenciais/identidade para o `auth` (`existsByEmail`, `findByEmail`, `findById`), com as projeções `UserCredentials` e `UserSummary`;
  - `UserPublicApi` (nome/avatar para `events`/`tasks`) — **pendente**, será adicionado quando esses módulos precisarem.
- **Não depende de nenhum módulo**: o `users` não importa tipos do `auth` — por isso o evento é declarado aqui (ver §6).
