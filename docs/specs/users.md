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

O módulo é dono da tabela `users`.

### Tabela `users`

| Campo | Tipo | Restrições |
|-------|------|------------|
| `id` | `UUID` | Chave primária, gerada automaticamente |
| `email` | `VARCHAR(255)` | Obrigatório, único |
| `name` | `VARCHAR(255)` | Obrigatório |
| `password_hash` | `VARCHAR(255)` | Obrigatório |
| `status` | `VARCHAR(32)` | Obrigatório, padrão `ACTIVE`; valores `ACTIVE`, `SUSPENDED`, `DELETED` |
| `email_verified` | `BOOLEAN` | Obrigatório, padrão `false` |
| `avatar_url` | `VARCHAR(500)` | Opcional |
| `created_at` | `TIMESTAMPTZ` | Obrigatório, preenchido na criação |
| `updated_at` | `TIMESTAMPTZ` | Obrigatório, preenchido na criação e atualizado nas alterações |

A exclusão de conta remove a linha (§5, regra 3); ela não usa o status `DELETED`.

> `password_hash`, `status` e `email_verified` pertencem ao fluxo de autenticação (`auth`): o módulo `users` **não os utiliza em nenhuma operação de perfil** e **nunca os expõe em DTOs de perfil**. No registro, o `UserRegisteredEventListener` persiste o hash vindo do `auth`, e `UserCredentials` (`users/api`) é a **única** projeção que o carrega — exclusivamente para o módulo `auth`.

### Entidade JPA

A entidade `com.auxiliocasamento.users.domain.User` mapeia a tabela, inclusive `password_hash`. O módulo `users` não usa `passwordHash` em nenhuma lógica nem o expõe em DTOs.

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

O contrato de perfil inclui também `avatarUrl` (coluna `avatar_url`) e `createdAt`, como adição retrocompatível aos campos acima.

> **Proibido** incluir `passwordHash` (nunca) e, em respostas de perfil público, o e-mail (ver `GET /users/:id`).

### `RegisterRequest`

O contrato de entrada do registro pertence ao módulo `auth` — ver `auth.md` §4.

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
- **204 No Content**: a conta é removida de fato
- **401**: senha incorreta
- **409**: a pessoa é titular (`owner_id`) de algum evento (`CANNOT_DELETE_LAST_OWNER`); nada é removido. Antes é preciso transferir a titularidade ou apagar o evento (§5, regra 3)
- Cascata: os refresh tokens (`auth.md` §3) e as participações em eventos (`event_members`) são removidos junto com a conta; as demais referências ao usuário seguem a regra de chave estrangeira declarada na spec do módulo dono

### `GET /users/:id`
- Retorna apenas `name` e `avatarUrl` (sem e-mail). Usado para exibir colaboradores em um evento.
- **200 OK**: `{ id, name, avatarUrl }`
- **404**: usuário não encontrado

---

## 5. Regras de negócio

1. O `User` é criado ao consumir o evento `UserRegisteredEvent` do módulo `auth`. Nunca criar `User` diretamente fora desse fluxo. O `UserRegisteredEventListener` (`users/application`) recebe o evento de forma síncrona e persiste a linha na mesma transação do registro, com o `INSERT` executado durante o tratamento do evento. O `auth` faz a pré-checagem de unicidade do e-mail e trata a corrida entre registros simultâneos (constraint `UNIQUE` → 409).
2. E-mail é imutável após o cadastro (a mudança de e-mail exige revalidação e fica para uma versão posterior).
3. A exclusão de conta é remoção real da linha. O banco a bloqueia (`events.owner_id` com `ON DELETE RESTRICT`) enquanto a pessoa for titular de qualquer evento existente: antes é preciso transferir a titularidade ou apagar o evento (`events.md` §5). O `users` declara uma interface (porta) para saber se a pessoa é titular de algum evento, e o `events` a implementa; o `users` não chama o `events`, pois isso criaria ciclo entre módulos (ADR-008).
4. `avatarUrl`, quando informado como string, deve ser uma URL válida (HTTPS); `null` explícito remove o avatar e campo ausente preserva o valor. Upload de arquivo é responsabilidade do módulo `shared` (storage).
5. `updatedAt` é atualizado automaticamente em qualquer PATCH.
6. `passwordHash`, `status` e `emailVerified` nunca são lidos, escritos ou expostos por este módulo fora do fluxo de registro/`auth`.

---

## 6. Eventos consumidos

| Evento | Publicado por | Ação |
|--------|--------------|------|
| `UserRegisteredEvent` | `auth` | Cria o registro `User` no banco (`UserRegisteredEventListener`) |

> A **classe** do evento vive em `users/api` (módulo dono do agregado), mas quem **publica** é o `auth`. Se fosse declarada em `auth`, o listener aqui criaria a dependência inversa `users → auth` e o Spring Modulith reprovaria o ciclo com `auth → users` (leitura de credenciais) — ver `auth.md` §11.

O evento carrega e-mail, nome e `passwordHash`. A violação de unicidade do e-mail não é tratada pelo listener: ela se propaga ao publicador. Por carregar um segredo, o evento não pode usar publicação persistida (`shared.md` §12).

---

## 7. Eventos publicados

| Evento | Consumido por | Dados |
|--------|--------------|-------|
| `UserDeletedEvent` | `notifications` (anonimiza `recipient_email` em `notification_log`) | `userId` |

As linhas ligadas à conta são tratadas pelas chaves estrangeiras do banco; o evento cuida apenas de efeitos que o banco não resolve. Como a remoção da conta desfaz o vínculo `recipient_id`, o evento precisa ser tratado antes do `DELETE` ou carregar o necessário para a anonimização.

---

## 8. Estrutura de pacotes

Os pacotes seguem as convenções do `AGENTS.md` §3.2, com estas regras próprias do módulo:

- `users/api` é interface nomeada (`@NamedInterface` no `package-info.java` do pacote): módulos *fechados* do Spring Modulith expõem por padrão apenas os tipos do pacote raiz; sem a anotação, o `ApplicationModules.verify()` reprova o `auth` ao consumir `UserAuthApi` e `UserRegisteredEvent` ("depend on non-exposed type").
- `UserRepository` fica em `domain/` (não em `infrastructure/`): com Spring Data, a interface do repositório é considerada parte da abstração de persistência do domínio.
- `RegisterRequest` (`auth/dto`) e `EmailAlreadyInUseException` (`auth/application`) pertencem ao `auth`, que orquestra o registro e verifica a unicidade (ver §1).

---

## 9. Exceções de domínio

| Classe | Situação | HTTP |
|--------|----------|------|
| `UserNotFoundException` | Usuário não encontrado | 404 |
| `CannotDeleteLastOwnerException` | Exclusão de conta de quem é titular de algum evento | 409 |

O e-mail já cadastrado (409) é tratado pelo `auth` (`EmailAlreadyInUseException`, `auth.md` §9).

---

## 10. Testes esperados

| Tipo | Cobertura mínima |
|------|-----------------|
| `UserServiceTest` (unitário) | Atualização de perfil, exclusão (happy path + restrições) |
| `UserRegisteredEventListenerTest` (unitário) | Criação de `User` a partir do evento (campos + status `ACTIVE`) e propagação da violação de unicidade para o publicador |
| `AuthServiceIT` (integração, Compose) | Fluxo ponta a ponta do registro via evento (o `users` é exercitado pelo `auth`) |
| `UserControllerIT` (integração com API e PostgreSQL/Compose) | Contrato HTTP e persistência do perfil e da exclusão de conta |
| Módulo (`ApplicationModules.verify()`) | Sem dependências circulares |

---

## 11. Dependências inter-módulo

- **Consome evento de**: `auth` (`UserRegisteredEvent` — classe declarada em `users/api`, ver §6)
- **Publica evento para**: `notifications` (`UserDeletedEvent`)
- **API pública**:
  - `UserAuthApi` (`users/api`) — credenciais/identidade para o `auth` (`existsByEmail`, `findByEmail`, `findById`), com as projeções `UserCredentials` (id, e-mail, nome, hash da senha e `active`) e `UserSummary` (identidade e `active`, sem hash, para `/auth/me` e refresh); `active` é verdadeiro somente com status `ACTIVE`;
  - porta de titularidade de eventos, declarada pelo `users` e implementada pelo `events` (§5, regra 3);
  - `UserPublicApi` (nome/avatar para `events`/`tasks`), introduzida quando esses módulos precisarem.
- **Não depende de nenhum módulo de negócio**: o `users` não importa tipos do `auth` — por isso o evento é declarado aqui (ver §6) e o usuário autenticado vem do `AuthenticatedUser`, do `shared` (`shared.md` §13, ADR-007) — nem chama o `events` (§5, regra 3).
