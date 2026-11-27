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

### Tabela `auth_refresh_tokens`

```sql
CREATE TABLE auth_refresh_tokens (
    id          UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    user_id     UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash  VARCHAR(64) NOT NULL UNIQUE,  -- SHA-256 hex do token opaco
    expires_at  TIMESTAMPTZ NOT NULL,
    revoked     BOOLEAN NOT NULL DEFAULT FALSE,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_refresh_tokens_user ON auth_refresh_tokens(user_id);
CREATE INDEX idx_refresh_tokens_hash ON auth_refresh_tokens(token_hash);
```

> Migração: `V2__auth_refresh_tokens.sql`

### Entidade JPA

```java
// com.auxiliocasamento.auth.domain.RefreshToken
@Entity
@Table(name = "auth_refresh_tokens")
public class RefreshToken {
    @Id UUID id;
    UUID userId;
    String tokenHash;
    Instant expiresAt;
    boolean revoked;
    Instant createdAt;
}
```

---

## 4. DTOs

### `RegisterRequest`
```java
record RegisterRequest(
    @NotBlank @Email String email,
    @NotBlank @Size(min = 2, max = 150) String name,
    @NotBlank @Size(min = 8, max = 72) String password
) {}
```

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
    AuthController.java
  application/
    AuthService.java
    JwtService.java
    RefreshTokenService.java
  domain/
    RefreshToken.java           # entidade JPA
    Role.java                   # enum
  infrastructure/
    RefreshTokenRepository.java
    SecurityConfig.java
    JwtAuthenticationFilter.java
  dto/
    RegisterRequest.java
    LoginRequest.java
    RefreshRequest.java
    AuthResponse.java
    UserSummaryResponse.java
```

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
