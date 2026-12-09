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

> `password_hash` pertence ao fluxo de autenticação (`auth`): o módulo `users` **não o utiliza em nenhuma operação de perfil** e **nunca o expõe em DTOs de perfil**. `status` e `email_verified` aparecem no `UserResponse` somente para leitura: nenhuma operação de perfil os altera. No registro, o `UserRegisteredEventListener` persiste o hash vindo do `auth`, e `UserCredentials` (`users/api`) é a **única** projeção que o carrega — exclusivamente para o módulo `auth`.

### Entidade JPA

A entidade `com.auxiliocasamento.users.domain.User` mapeia a tabela, inclusive `password_hash`. O módulo `users` não usa `passwordHash` em nenhuma lógica nem o expõe em DTOs.

---

## 3. DTOs

### `UpdateProfileRequest`

Corpo do `PATCH`, com dois campos. Cada um distingue **ausente**, **`null` explícito** e **valor**:

| Campo | Ausente | `null` | String |
|---|---|---|---|
| `name` | preserva o valor atual | inválido (422) | espaços das pontas removidos antes de validar; 2 a 255 caracteres; em branco é inválido (422) |
| `avatarUrl` | preserva o valor atual | remove o avatar | URI parseável, esquema `https`, host não vazio, máximo de 500 caracteres; `""` é inválido (422) |

E-mail, senha, `passwordHash`, `status` e `emailVerified` não são alteráveis por esta rota: se enviados, são ignorados. A implementação precisa distinguir campo omitido de `null` explícito; Bean Validation aplicada diretamente a um record comum não expressa essa diferença.

### `UserResponse`
```java
record UserResponse(
    UUID id,
    String email,
    String name,
    String status,          // "ACTIVE", "SUSPENDED" ou "DELETED"; somente leitura
    boolean emailVerified,  // somente leitura
    String avatarUrl,       // sempre presente; null quando não há avatar
    Instant createdAt       // ISO-8601 UTC
) {}
```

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
- **200 OK**: `UserResponse` da conta do token
- **401**: sem access token válido (`UNAUTHORIZED`, `auth.md` §7), ou access token válido de uma conta que não existe mais (`INVALID_TOKEN`)
- A rota não consulta o status da conta: um access token ainda válido de conta inativa é aceito (`auth.md` §6)

### `PATCH /users/me`
- **Body**: `UpdateProfileRequest`
- **200 OK**: `UserResponse` atualizado
- **400**: JSON malformado (`MALFORMED_REQUEST`)
- **401**: como em `GET /users/me`
- **422**: validação (`VALIDATION_ERROR`); nenhum campo é alterado
- Altera somente a conta do token, identificada pelo `AuthenticatedUser` (`shared.md` §13); a rota não aceita identificador de usuário
- Campo ausente preserva o valor atual; `avatarUrl: null` remove o avatar; `name: null` é inválido

### `DELETE /users/me`
- **Body**: `DeleteAccountRequest` (confirmação de senha)
- **204 No Content**: a conta é removida de fato
- **401**: senha incorreta (`INVALID_CREDENTIALS`, mensagem `Credenciais inválidas`)
- **409**: a pessoa é titular (`owner_id`) de algum evento (`ACCOUNT_OWNS_EVENTS`); nada é removido. Antes é preciso transferir a titularidade ou apagar o evento (§5, regra 3). A mesma resposta vale quando a titularidade surgir entre a verificação e a remoção: a violação da chave estrangeira responde o mesmo 409
- Cascata: os refresh tokens (`auth.md` §3) e as participações em eventos (`event_members`) são removidos junto com a conta; as demais referências ao usuário seguem a regra de chave estrangeira declarada na spec do módulo dono

### `GET /users/:id`
- Retorna apenas `name` e `avatarUrl` (sem e-mail). Usado para exibir os membros de um evento.
- **200 OK**: `{ id, name, avatarUrl }`
- **404**: usuário não encontrado

---

## 5. Regras de negócio

1. O `User` é criado ao consumir o evento `UserRegisteredEvent` do módulo `auth`. Nunca criar `User` diretamente fora desse fluxo. O `UserRegisteredEventListener` (`users/application`) recebe o evento de forma síncrona e persiste a linha na mesma transação do registro, com o `INSERT` executado durante o tratamento do evento. O `auth` faz a pré-checagem de unicidade do e-mail e trata a corrida entre registros simultâneos (constraint `UNIQUE` → 409).
2. E-mail é imutável após o cadastro (a mudança de e-mail exige revalidação e fica para uma versão posterior).
3. A exclusão de conta é remoção real da linha. O banco a bloqueia (`events.owner_id` com `ON DELETE RESTRICT`) enquanto a pessoa for titular de qualquer evento existente: antes é preciso transferir a titularidade ou apagar o evento (`events.md` §5). O `users` declara uma interface (porta) para saber se a pessoa é titular de algum evento, e o `events` a implementa; o `users` não chama o `events`, pois isso criaria ciclo entre módulos (ADR-008).
4. `avatarUrl`, quando informado como string, deve ser uma URI parseável, com esquema `https`, host não vazio e no máximo 500 caracteres; `""` é inválido. `null` explícito remove o avatar e campo ausente preserva o valor. Upload de arquivo é responsabilidade do módulo `shared` (storage).
5. `updatedAt` muda somente quando algum valor da conta muda: um PATCH vazio ou que repete os valores atuais não o altera.
6. `passwordHash` só é gravado no fluxo de registro e só sai do módulo para o `auth` (`UserCredentials`); operações de perfil não o leem, não o alteram e não o expõem. `status` e `emailVerified` são expostos no `UserResponse` somente para leitura; operações de perfil não os alteram.
7. Nome: os espaços das pontas são removidos **antes** da validação, no cadastro (`auth.md` §4) e no PATCH; o valor aparado deve ter de 2 a 255 caracteres, não pode ficar em branco e é o que se persiste.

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
| `UserNotFoundException` | Usuário não encontrado (`GET /users/:id`) | 404 |
| Exceção própria do `users` (código `INVALID_TOKEN`) | Access token válido de uma conta que não existe mais, em `/users/me` | 401 |
| Exceção própria do `users` (código `INVALID_CREDENTIALS`, mensagem `Credenciais inválidas`) | Senha incorreta na confirmação do `DELETE /users/me` | 401 |
| `CannotDeleteEventOwnerException` (código `ACCOUNT_OWNS_EVENTS`) | Exclusão de conta de quem é titular de algum evento | 409 |

O e-mail já cadastrado (409) é tratado pelo `auth` (`EmailAlreadyInUseException`, `auth.md` §9).

---

## 10. Testes esperados

| Tipo | Cobertura mínima |
|------|-----------------|
| `UserServiceTest` (unitário) | Atualização de perfil (aplicação seletiva, `updatedAt`, conta inexistente), exclusão (happy path + restrições) |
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
  - porta de titularidade de eventos (`EventOwnershipQuery`, `users/api`, método `isOwner(UUID)`), declarada pelo `users` e implementada pelo `events`; ausência de implementação significa que ninguém é titular (§5, regra 3);
  - `UserPublicApi` (`users/api`, método `findProfiles(Collection<UUID>)`): nome e avatar em lote, com a projeção `UserProfile` (id, nome e `avatarUrl`, sem e-mail), para `events` e `tasks`; ids sem conta ficam fora do resultado.
- **Não depende de nenhum módulo de negócio**: o `users` não importa tipos do `auth` — por isso o evento é declarado aqui (ver §6) e o usuário autenticado vem do `AuthenticatedUser`, do `shared` (`shared.md` §13, ADR-007) — nem chama o `events` (§5, regra 3).
