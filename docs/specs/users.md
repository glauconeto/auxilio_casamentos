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

```sql
CREATE TABLE users (
    id            UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    email         VARCHAR(255) NOT NULL UNIQUE,
    name          VARCHAR(255) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,  -- gerenciado pelo módulo auth
    avatar_url    VARCHAR(500),
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);
```

> `password_hash` pertence ao domínio `auth`; o módulo `users` não lê nem escreve esse campo.

### Entidade JPA

```java
// com.auxiliocasamento.users.domain.User
@Entity
@Table(name = "users")
public class User {
    @Id UUID id;
    String email;
    String name;
    String avatarUrl;
    Instant createdAt;
    Instant updatedAt;
    // password_hash NOT mapeado aqui
}
```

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
    String name,
    String email,
    String avatarUrl,
    Instant createdAt
) {}
```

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
2. E-mail é imutável após o cadastro (mudança de e-mail é feature futura que exige revalidação).
3. Antes de excluir a conta, verificar que o usuário não é o único `OWNER` de algum evento ativo. Se for, impedir a exclusão ou exigir transferência de ownership.
4. `avatarUrl` deve ser uma URL válida (HTTPS). Upload de arquivo é responsabilidade do módulo `shared` (storage).
5. `updatedAt` é atualizado automaticamente em qualquer PATCH.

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
    UserController.java
  application/
    UserService.java
    UserRegisteredEventListener.java
  domain/
    User.java
  infrastructure/
    UserRepository.java
  dto/
    UpdateProfileRequest.java
    UserResponse.java
    DeleteAccountRequest.java
```

---

## 9. Exceções de domínio

| Classe | Situação | HTTP |
|--------|----------|------|
| `UserNotFoundException` | Usuário não encontrado | 404 |
| `CannotDeleteLastOwnerException` | Único owner de evento ativo | 409 |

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
