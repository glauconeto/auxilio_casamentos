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

> `password_hash`, `status` e `email_verified` pertencem ao fluxo de autenticação (`auth`): o módulo `users` **não lê nem escreve** esses campos em nenhuma operação de perfil e **nunca os expõe** em DTOs. Eles só são preenchidos no registro e alterados pelo fluxo `auth`.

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
    @NotBlank @Size(min = 2, max = 150) String name,
    @Size(max = 500) String avatarUrl   // URL validada
) {}
```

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

> **Estado atual**: vive em `com.auxiliocasamento.users.dto`. Alvo: mover para `com.auxiliocasamento.auth.dto`, já que registro é responsabilidade do `auth` (ver §1).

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
   > **Estado atual**: `UserService.register()` ainda cria o `User` diretamente (etapas 1-2, transição). Próxima etapa: `auth` publica `UserRegisteredEvent` e um `UserRegisteredEventListener` neste módulo assume a criação — a regra acima passa a valer integralmente.
2. E-mail é imutável após o cadastro (mudança de e-mail é feature futura que exige revalidação).
3. Antes de excluir a conta, verificar que o usuário não é o único `OWNER` de algum evento ativo. Se for, impedir a exclusão ou exigir transferência de ownership.
4. `avatarUrl` deve ser uma URL válida (HTTPS). Upload de arquivo é responsabilidade do módulo `shared` (storage).
5. `updatedAt` é atualizado automaticamente em qualquer PATCH.
6. `passwordHash`, `status` e `emailVerified` nunca são lidos, escritos ou expostos por este módulo fora do fluxo de registro/`auth`.

---

## 6. Eventos consumidos

| Evento | Publicado por | Ação |
|--------|--------------|------|
| `UserRegisteredEvent` | `auth` | Cria o registro `User` no banco |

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
    UserController.java            # pendente
  application/
    UserService.java
    UserRegisteredEventListener.java  # pendente (etapa do módulo auth)
    EmailAlreadyInUseException.java   # atual
    UserNotFoundException.java         # atual
  domain/
    User.java
    UserRepository.java            # atual: repository no pacote domain
  infrastructure/                  # vazio hoje
  dto/
    RegisterRequest.java           # atual → mover para auth/dto
    UpdateProfileRequest.java      # pendente
    UserResponse.java
    DeleteAccountRequest.java      # pendente
```

> **Desvios em relação ao alvo**:
> - `UserRepository` está em `domain/` (não em `infrastructure/`). Mantido assim: com Spring Data, a interface do repositório é considerada parte da abstração de persistência do domínio.
> - `EmailAlreadyInUseException` e `UserNotFoundException` estão em `application/` e não em uma pasta de exceções — padrão adotado nas etapas 1-2 e mantido nos próximos módulos.
> - Não existem controllers nem `UserRegisteredEventListener` ainda.

---

## 9. Exceções de domínio

| Classe | Situação | HTTP |
|--------|----------|------|
| `UserNotFoundException` | Usuário não encontrado | 404 |
| `EmailAlreadyInUseException` | E-mail já cadastrado (hoje neste módulo) | 409 |
| `CannotDeleteLastOwnerException` | Único owner de evento ativo | 409 |

> `EmailAlreadyInUseException` migra para `auth` quando o registro passar a ser orquestrado por lá (ver §5.1).

---

## 10. Testes esperados

| Tipo | Cobertura mínima |
|------|-----------------|
| `UserServiceTest` (unitário) | Atualização de perfil, exclusão (happy path + restrições) |
| `UserRegisteredEventListenerTest` | Criação de User ao receber evento |
| `UserControllerIT` (`@WebMvcTest`) | Contrato HTTP dos endpoints |
| Módulo (`ApplicationModules.verify()`) | Sem dependências circulares |

---

## 11. Dependências inter-módulo

- **Consome evento de**: `auth` (`UserRegisteredEvent`)
- **Publica evento para**: `events`, `tasks`, `notifications` (`UserDeletedEvent`)
- **API pública**: `UserPublicApi` — interface que outros módulos usam para buscar nome/avatar por `userId` sem acessar internals.
