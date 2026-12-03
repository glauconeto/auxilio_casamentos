# Spec — Módulo `auth`

> Pacote: `com.auxiliocasamento.auth`
> Responsabilidade: autenticação, emissão e renovação de tokens JWT, autorização (RBAC).

---

## 1. Responsabilidades

- Registro de novos usuários.
- Login e emissão de access token (JWT curto) + refresh token (opaco, armazenado em hash no banco).
- Renovação do access token via refresh token.
- Logout (invalidação do refresh token).
- Perfil do usuário autenticado (`/auth/me`).
- Configuração do `SecurityFilterChain` (Spring Security).
- Definição dos papéis do sistema (enum `Role`).

Este módulo **não** gerencia dados de perfil além do básico de autenticação — isso é responsabilidade do módulo `users`.

---

## 2. Papéis (RBAC)

| Role | Descrição |
|---|---|
| `OWNER` | Casal — dono do evento; acesso total |
| `ASSESSOR` | Assessor/planner contratado; gestão de convidados, evento, fornecedores; leitura de financeiro |
| `COLLABORATOR` | Padrinho/madrinha; leitura + confirmação de tarefas atribuídas |
| `GUEST` | Acesso via link público (RSVP, lista de desejos); sem autenticação obrigatória |
| `VENDOR` | Fornecedor; visualização dos próprios contratos/pagamentos |

> O papel é vinculado ao `EventMember` (módulo `events`), não ao `User` diretamente. Um mesmo usuário pode ter papéis diferentes em eventos distintos.

---

## 3. Modelo de dados

### Tabela `refresh_tokens`

> Implementada na migração `V2__auth_users.sql` (a spec original previa `auth_refresh_tokens`; o nome adotado foi `refresh_tokens`, alinhado ao prefixo já usado em `V1__init.sql`).

```sql
CREATE TABLE refresh_tokens (
    id          UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    user_id     UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash  VARCHAR(128) NOT NULL UNIQUE,  -- SHA-256 hex do token opaco
    expires_at  TIMESTAMPTZ NOT NULL,
    revoked_at  TIMESTAMPTZ,                  -- NULL = ativo
    user_agent  VARCHAR(255),
    ip          VARCHAR(64),
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_refresh_tokens_user ON refresh_tokens(user_id);
CREATE INDEX idx_refresh_tokens_hash ON refresh_tokens(token_hash);
```

> A revogação é registrada por **data** (`revoked_at`), não por flag booleana — permite auditoria de quando o token foi revogado. `user_agent`/`ip` são opcionais e servem a detecção de uso suspeito.

### Entidade JPA

```java
// com.auxiliocasamento.auth.domain.RefreshToken
@Entity
@Table(name = "refresh_tokens")
public class RefreshToken {
    @Id UUID id;
    UUID userId;
    String tokenHash;
    OffsetDateTime expiresAt;
    OffsetDateTime revokedAt;   // null = ativo
    String userAgent;
    String ip;
    OffsetDateTime createdAt;

    public boolean isRevoked() { return revokedAt != null; }
    public boolean isExpired() { return expiresAt.isBefore(OffsetDateTime.now()); }
}
```

---

## 4. DTOs

### `RegisterRequest`
```java
record RegisterRequest(
    @NotBlank @Email @Size(max = 255) String email,
    @NotBlank @Size(min = 2, max = 255) String name,
    @NotBlank @Size(min = 8, max = 128) String password
) {}
```

> **Implementado**: movido para `com.auxiliocasamento.auth.dto.RegisterRequest` na Etapa 3 — o registro é orquestrado pelo `auth`, então o DTO vive aqui (mesmos limites de validação).

### `LoginRequest`
```java
record LoginRequest(
    @NotBlank @Email String email,
    @NotBlank String password
) {}
```

### `RefreshRequest`
```java
record RefreshRequest(
    @NotBlank String refreshToken
) {}
```

### `AuthResponse`
```java
record AuthResponse(
    String accessToken,
    String refreshToken,
    long expiresIn,       // segundos até expirar o access token
    UserSummaryResponse user
) {}
```

### `UserSummaryResponse`
```java
record UserSummaryResponse(
    UUID id,
    String name,
    String email
) {}
```

---

## 5. Endpoints

Base: `/api/v1/auth`

> **Etapa 4**: os endpoints estão implementados em `AuthController` (`auth/api`), que valida o DTO e delega ao `AuthService` (Etapa 3). O IP do rate limit vem de `X-Forwarded-For` (proxy) ou do endereço remoto.

| Método | Path | Auth | Descrição |
|--------|------|------|-----------|
| `POST` | `/auth/register` | ❌ público | Cria conta + retorna tokens |
| `POST` | `/auth/login` | ❌ público | Autentica + retorna tokens |
| `POST` | `/auth/refresh` | ❌ público (token no body) | Renova access token |
| `POST` | `/auth/logout` | ✅ Bearer | Revoga refresh token |
| `GET`  | `/auth/me` | ✅ Bearer | Retorna usuário autenticado |

### `POST /auth/register`
- **Body**: `RegisterRequest`
- **201 Created**: `AuthResponse`
- **409 Conflict**: e-mail já cadastrado (`EMAIL_ALREADY_IN_USE`)
- **422 Unprocessable Entity**: validação do DTO
- **429 Too Many Requests**: limite de registros por IP (`RATE_LIMITED`) — 5 req/min (`api.md` §8), consumido **antes** de qualquer trabalho
- **Implementado**: `AuthService` (Etapa 3) + `AuthController` (Etapa 4) — `AuthService.register()` valida, normaliza e-mail/nome, faz o hash BCrypt e publica `UserRegisteredEvent`; o `UserRegisteredEventListener` (módulo `users`) cria a linha na **mesma transação** e o `auth` relê o id para emitir os tokens (ver §11). A pré-checagem de unicidade é via `UserAuthApi.existsByEmail()`; a corrida entre dois registros simultâneos é fechada pela constraint UNIQUE, que o `auth` converte em 409.

### `POST /auth/login`
- **Body**: `LoginRequest`
- **200 OK**: `AuthResponse`
- **401 Unauthorized**: credenciais inválidas (`INVALID_CREDENTIALS`) — e-mail inexistente, senha incorreta ou conta inativa (`status != ACTIVE`), **sempre com a mesma mensagem** (evita enumeração, §6.8)
- **429 Too Many Requests**: limite de tentativas por IP (`RATE_LIMITED`)
- Rate limiting: 10 tentativas / minuto por IP — janela fixa no Redis (`RateLimiter`, config `app.security.rate-limits.login`), consumida **antes** da checagem de credenciais (protege o BCrypt contra força bruta)
- **Implementado**: `AuthService` (Etapa 3) + `AuthController` (Etapa 4) — `AuthService.login()`.

### `POST /auth/refresh`
- **Body**: `RefreshRequest`
- **200 OK**: novo `AuthResponse` (tokens rotacionados)
- **401 Unauthorized**: token inválido, expirado ou revogado (`INVALID_REFRESH_TOKEN`)
- **Implementado**: `AuthService` (Etapa 3) + `AuthController` (Etapa 4) — `AuthService.refresh()` orquestra `RefreshTokenService.rotate()` — o token antigo é revogado na hora; reutilizá-lo depois disso falha (detecta roubo de token).

### `POST /auth/logout`
- **Header**: `Authorization: Bearer <accessToken>`
- **Body**: `RefreshRequest`
- **204 No Content**
- **401 Unauthorized**: não autenticado
- **Implementado**: `AuthService` (Etapa 3) + `AuthController` (Etapa 4) — `AuthService.logout()` → `RefreshTokenService.revoke()` (idempotente).

### `GET /auth/me`
- **Header**: `Authorization: Bearer <accessToken>`
- **200 OK**: `UserSummaryResponse`
- **401 Unauthorized**
- **Implementado**: `AuthService` (Etapa 3) + `AuthController` (Etapa 4) — `AuthService.me()` — se a conta não existir mais (ex.: excluída), responde 401: o token deixa de valer.

---

## 6. Regras de negócio

1. **Senha**: armazenar apenas o hash BCrypt (`strength = 12`). Nunca logar ou expor.
2. **Access token**: JWT assinado com HS256, TTL 15 minutos. Payload: `sub` (userId), `iat`, `exp`.
3. **Refresh token**: string aleatória (UUID v4 ou `SecureRandom` 32 bytes → hex). Armazenar apenas o SHA-256 no banco. TTL 7 dias.
4. **Rotação de refresh token**: a cada `/refresh`, o token antigo é revogado e um novo par é emitido.
5. **E-mail único**: verificado na camada de serviço com exceção `EmailAlreadyInUseException` → 409.
   > **Implementado (Etapa 3)**: pré-checagem em `AuthService.register()` via `UserAuthApi.existsByEmail()`, com e-mail normalizado (minúsculo, sem espaços) — a mesma normalização usada no login.
6. **Expiração**: tokens expirados retornam 401; refresh expirado exige novo login.
7. **Logout**: revoga o refresh token específico. O access token permanece válido até expirar (TTL curto mitiga isso).
8. Nunca expor detalhes de qual campo falhou em erro de autenticação (evitar enumeração de e-mails).
   > **Implementado (Etapa 3)**: `InvalidCredentialsException` tem mensagem única para os três casos (e-mail inexistente, senha errada, conta inativa) — coberto por teste comparando as mensagens.
9. **Conta inativa**: `status != ACTIVE` (SUSPENDED/DELETED) não autentica — mesmo com a senha correta. O `users` expõe isso como o flag `active` de `UserCredentials`; o `auth` não conhece o vocabulário de status do `users`.

---

## 7. Configuração de segurança

Localização: `com.auxiliocasamento.auth.infrastructure.SecurityConfig`

```
Endpoints públicos (permitAll):
  POST /api/v1/auth/register
  POST /api/v1/auth/login
  POST /api/v1/auth/refresh
  GET  /rsvp/**
  GET  /api/v1/registry/public/**
  GET  /api/v1/registry/*/reserve  (POST, anônimo)
  GET  /actuator/health            (healthcheck do container Docker — ver infra/compose)

Endpoints autenticados:
  Tudo mais em /api/v1/**

CORS: origins configuradas via env CORS_ALLOWED_ORIGINS
CSRF: desabilitado (stateless/JWT)
Session: STATELESS
```

---

## 8. Estrutura de pacotes

```
com.auxiliocasamento.auth/
  package-info.java              # @NamedInterface no api/ — ver nota abaixo
  api/
    AuthenticatedUser.java        # feito (Etapa 2) — principal + currentUserId()
    AuthController.java           # feito (Etapa 4) — os 5 endpoints + X-Forwarded-For
  application/
    AuthService.java              # feito (Etapa 3) — register/login/refresh/logout/me
    JwtService.java               # feito (Etapa 1)
    RefreshTokenService.java      # feito (Etapa 1)
    EmailAlreadyInUseException.java      # feito (Etapa 3) — migrou de users (§9)
    InvalidCredentialsException.java     # feito (Etapa 3)
    RateLimitExceededException.java       # feito (Etapa 3, renomeado na Etapa 4) — 429
    InvalidTokenException.java    # feito (Etapa 1) — hoje estende ApiException (401)
    InvalidRefreshTokenException.java    # feito (Etapa 1) — hoje estende ApiException (401)
    IssuedRefreshToken.java
  domain/
    RefreshToken.java             # feito (Etapa 1)
    RefreshTokenRepository.java   # feito (Etapa 1)
    Role.java                     # feito (Etapa 1)
  infrastructure/
    SecurityConfig.java           # feito (Etapa 2)
    JwtAuthenticationFilter.java  # feito (Etapa 2)
    JsonAuthenticationEntryPoint.java  # feito (Etapa 2) — 401 no envelope padrão
    JsonAccessDeniedHandler.java      # feito (Etapa 2) — 403 no envelope padrão
    RateLimiter.java              # feito (Etapa 3; generalizado na Etapa 4) — escopos login/register
  dto/
    RegisterRequest.java          # feito (Etapa 3) — movido de users/dto
    LoginRequest.java             # feito (Etapa 1)
    RefreshRequest.java           # feito (Etapa 1)
    AuthResponse.java             # feito (Etapa 1)
    UserSummaryResponse.java      # feito (Etapa 1)
```

> **Desvio em relação ao alvo original**: `RefreshTokenRepository` vive em `domain/`, não em `infrastructure/` — mesmo padrão adotado no módulo `users` (`UserRepository` em `domain/`).
>
> Os handlers JSON de 401/403 vivem no `auth/infrastructure` porque dependem do atributo de requisição definido pelo filtro JWT; o envelope em si (`ErrorResponse`) é do `shared`.
>
> **Nota (Etapa 3)**: `auth/api` leva `@NamedInterface` no `package-info.java` — módulos *fechados* do Spring Modulith só expõem por padrão os tipos do pacote raiz; sem a anotação, `ApplicationModules.verify()` reprova outros módulos ao consumir `AuthenticatedUser` (mesma regra de `users/api`).

---

## 9. Exceções de domínio

| Classe | Situação | HTTP |
|--------|----------|------|
| `EmailAlreadyInUseException` | E-mail já cadastrado (Etapa 3: migrou de `users` para cá) | 409 |
| `InvalidCredentialsException` | Login inválido (mensagem única) | 401 |
| `InvalidRefreshTokenException` | Refresh inválido/expirado/revogado | 401 |
| `RateLimitExceededException` | Limite por IP em endpoint público: login 10/min e registro 5/min (`api.md` §8) | 429 |
| `InvalidTokenException` | JWT ausente/inválido/expirado (via filtro) | 401 |

> Todas estendem `shared.api.ApiException` (status + `code` declarados na própria exceção; a 429 carrega o header `Retry-After` com os segundos até a janela expirar): o `GlobalExceptionHandler` as mapeia para o envelope da API sem que o `shared` conheça os tipos do `auth` (spec `shared.md` §2).

---

## 10. Testes esperados

| Tipo | Cobertura mínima |
|------|-----------------|
| `AuthServiceTest` (unitário) ✅ Etapa 3-4 (14 casos) | Registro (evento + tokens + normalização + rate limit), login (válido, senha errada, e-mail inexistente com mensagem igual, conta inativa, rate limit), refresh (rotação + token inválido), logout, me (ok + conta excluída), corrida de e-mail único |
| `AuthServiceIT` (integração, compose) ✅ Etapa 3 (7 casos) | Fluxo ponta a ponta: register → login → me; duplicado → 409; rate limit 11ª tentativa → 429; refresh com reuso → 401; logout idempotente |
| `JwtServiceTest` (unitário) | Emissão, validação, expiração de tokens |
| `AuthControllerIT` (integração, compose) ✅ Etapa 4 (9 casos) | Contrato HTTP de cada endpoint: 201 + `/me`, duplicado 409, validação 422, login 200/401, rate limit 429 (login e registro), refresh com reuso 401, logout 204/exige Bearer, `/me` sem token 401 |
| Módulo (`ApplicationModules.verify()`) | Sem dependências circulares |

---

## 11. Dependências inter-módulo

- **Produz**: interface pública `AuthenticatedUser` (no pacote `auth/api`, exposto com `@NamedInterface`) consumida por outros módulos para obter o `userId` corrente; e publica o evento `UserRegisteredEvent` (Etapa 3).
- **Consome (Etapa 3)**: a API pública `users/api` — `UserAuthApi` (credenciais/identidade para login, registro e `/auth/me`), `UserRegisteredEvent` e as projeções `UserCredentials`/`UserSummary`. O `auth` **nunca** acessa `users/domain`.
  > **Por que o evento é declarado em `users/api`**: com leitura de credenciais, a direção `auth → users` é inevitável; se o evento fosse declarado em `auth`, o listener em `users` criaria o sentido inverso e o Spring Modulith reprovaria o **ciclo** entre módulos fechados. Declarar o evento no módulo dono do agregado (DDD: descreve a criação de um `User`) mantém uma única direção de dependência. O `users` continua **não dependendo do `auth`**.
- **Tabela `users`** (módulo `users`): `auth` referencia `user_id` via FK nos refresh tokens; o acesso aos dados é pela API pública, não por entidades.
