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

> **Estado atual**: implementado em `com.auxiliocasamento.users.dto.RegisterRequest` (etapas 1-2). Alvo: mover para `com.auxiliocasamento.auth.dto` junto com a implementação do módulo `auth`, mantendo os mesmos limites de validação.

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
- **Fluxo alvo**: `auth` valida os dados e publica `UserRegisteredEvent`; o módulo `users` consome o evento e cria o registro `User` (ver §11).
  > **Estado atual**: a criação ainda acontece em `com.auxiliocasamento.users.application.UserService.register()` (etapas 1-2), que também faz o hash da senha. A extração para o fluxo por evento é a próxima etapa deste módulo.

### `POST /auth/login`
- **Body**: `LoginRequest`
- **200 OK**: `AuthResponse`
- **401 Unauthorized**: credenciais inválidas (`INVALID_CREDENTIALS`)
- Rate limiting: 10 tentativas / minuto por IP

### `POST /auth/refresh`
- **Body**: `RefreshRequest`
- **200 OK**: novo `AuthResponse` (tokens rotacionados)
- **401 Unauthorized**: token inválido, expirado ou revogado (`INVALID_REFRESH_TOKEN`)

### `POST /auth/logout`
- **Header**: `Authorization: Bearer <accessToken>`
- **Body**: `RefreshRequest`
- **204 No Content**
- **401 Unauthorized**: não autenticado

### `GET /auth/me`
- **Header**: `Authorization: Bearer <accessToken>`
- **200 OK**: `UserSummaryResponse`
- **401 Unauthorized**

---

## 6. Regras de negócio

1. **Senha**: armazenar apenas o hash BCrypt (`strength = 12`). Nunca logar ou expor.
2. **Access token**: JWT assinado com HS256, TTL 15 minutos. Payload: `sub` (userId), `iat`, `exp`.
3. **Refresh token**: string aleatória (UUID v4 ou `SecureRandom` 32 bytes → hex). Armazenar apenas o SHA-256 no banco. TTL 7 dias.
4. **Rotação de refresh token**: a cada `/refresh`, o token antigo é revogado e um novo par é emitido.
5. **E-mail único**: verificado na camada de serviço com exceção `EmailAlreadyInUseException` → 409.
6. **Expiração**: tokens expirados retornam 401; refresh expirado exige novo login.
7. **Logout**: revoga o refresh token específico. O access token permanece válido até expirar (TTL curto mitiga isso).
8. Nunca expor detalhes de qual campo falhou em erro de autenticação (evitar enumeração de e-mails).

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
  api/
    AuthenticatedUser.java        # feito (Etapa 2) — principal + currentUserId()
    AuthController.java           # pendente (Etapa 4)
  application/
    JwtService.java               # feito (Etapa 1)
    RefreshTokenService.java      # feito (Etapa 1)
    AuthService.java              # pendente (Etapa 3)
    InvalidTokenException.java
    InvalidRefreshTokenException.java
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
  dto/
    LoginRequest.java             # feito (Etapa 1)
    RefreshRequest.java           # feito (Etapa 1)
    AuthResponse.java             # feito (Etapa 1)
    UserSummaryResponse.java      # feito (Etapa 1)
    RegisterRequest.java          # hoje em users/dto → mover aqui na Etapa 3
```

> **Desvio em relação ao alvo original**: `RefreshTokenRepository` vive em `domain/`, não em `infrastructure/` — mesmo padrão adotado no módulo `users` (`UserRepository` em `domain/`).
>
> Os handlers JSON de 401/403 vivem no `auth/infrastructure` porque dependem do atributo de requisição definido pelo filtro JWT; o envelope em si (`ErrorResponse`) é do `shared`.

---

## 9. Exceções de domínio

| Classe | Situação | HTTP |
|--------|----------|------|
| `EmailAlreadyInUseException` | E-mail já cadastrado | 409 |
| `InvalidCredentialsException` | Login inválido | 401 |
| `InvalidRefreshTokenException` | Refresh inválido/expirado/revogado | 401 |

---

## 10. Testes esperados

| Tipo | Cobertura mínima |
|------|-----------------|
| `AuthServiceTest` (unitário) | Registro, login, refresh, logout; casos de erro |
| `JwtServiceTest` (unitário) | Emissão, validação, expiração de tokens |
| `AuthControllerIT` (`@WebMvcTest`) | Contrato HTTP de cada endpoint |
| Módulo (`ApplicationModules.verify()`) | Sem dependências circulares |

---

## 11. Dependências inter-módulo

- **Produz**: interface pública `AuthenticatedUser` (ou extrai do `SecurityContext`) consumida por outros módulos para obter o `userId` corrente.
- **Consome**: nenhuma dependência de outros módulos de negócio.
- **Tabela `users`** (módulo `users`): `auth` apenas referencia `user_id` via FK; não acessa o módulo `users` diretamente. A criação do `User` no registro é feita via evento de domínio `UserRegisteredEvent` publicado pelo `auth` e consumido pelo `users`.
