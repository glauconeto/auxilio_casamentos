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
| `OWNER` | Casal — membro do evento; acesso total (no máximo dois por evento, `events.md` §5) |
| `GUEST` | Acesso via link público (RSVP, lista de desejos); sem autenticação obrigatória |

Não há papéis intermediários (assessor, padrinhos, fornecedores): ADR-010.

> O papel é vinculado ao `EventMember` (módulo `events`), não ao `User` diretamente. Um mesmo usuário pode ter papéis diferentes em eventos distintos.

---

## 3. Modelo de dados

O módulo `auth` é dono da tabela `refresh_tokens`.

### Tabela `refresh_tokens`

| Campo | Tipo | Restrições | Descrição |
|---|---|---|---|
| `id` | UUID | chave primária | Identificador do registro |
| `user_id` | UUID | obrigatório; FK `users(id)` com `ON DELETE CASCADE`; indexado | Dono do token; excluir o usuário apaga os seus tokens |
| `token_hash` | texto (máx. 128) | obrigatório; único; indexado | SHA-256 hex do token opaco; o valor puro nunca é persistido |
| `expires_at` | data/hora com fuso | obrigatório | Fim da validade |
| `revoked_at` | data/hora com fuso | opcional | `NULL` = não revogado |
| `user_agent` | texto (máx. 255) | opcional; valor maior é truncado | `User-Agent` da requisição que emitiu o token |
| `ip` | texto (máx. 64) | opcional | IP do cliente que emitiu o token (§5) |
| `created_at` | data/hora com fuso | obrigatório; preenchido na criação | Emissão do registro |

Um token é válido enquanto não estiver revogado (`revoked_at` nulo) nem expirado (`expires_at` no passado).

> A revogação é registrada por **data** (`revoked_at`), não por flag booleana — permite auditoria de quando o token foi revogado. `user_agent`/`ip` são opcionais e servem a detecção de uso suspeito.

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

> O registro é orquestrado pelo `auth`, por isso o DTO pertence a este módulo (`com.auxiliocasamento.auth.dto`).
>
> Os espaços das pontas de `name` são removidos **antes** da validação: o limite de 2 a 255 caracteres e a recusa de nome em branco valem sobre o valor aparado, que é o persistido (`users.md` §5).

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

Os endpoints ficam em `AuthController` (`auth/api`), que valida o DTO e delega ao `AuthService`.

**IP do cliente** (usado no rate limit e gravado no refresh token): o endereço remoto da conexão. Os headers `X-Forwarded-For` e `X-Real-IP` só são considerados quando essa conexão vem de um proxy confiável, listado por IP ou faixa CIDR em `app.security.trusted-proxies` (env `TRUSTED_PROXIES`, vazia por padrão). Nesse caso vale o primeiro endereço não confiável de `X-Forwarded-For`, lido da direita para a esquerda (se todos forem confiáveis, o primeiro da lista); na falta dele, `X-Real-IP`; na falta de ambos, o endereço remoto. O proxy confiável precisa acrescentar ou sobrescrever `X-Forwarded-For`. Uma entrada inválida na lista impede a aplicação de subir.

**Rate limiting de login e registro**: janela fixa por IP no Redis (`RateLimiter` no `shared`, configuração `app.security.rate-limits.login` e `app.security.rate-limits.register`), válida entre instâncias. Ao exceder, 429 `RATE_LIMITED` com o header `Retry-After` (`api.md` §8).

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
- Fluxo (`AuthService.register()`): normaliza o e-mail (§6.5), com o nome já aparado antes da validação (§4); verifica a unicidade via `UserAuthApi.existsByEmail()`; gera o hash BCrypt da senha; publica `UserRegisteredEvent`. O `UserRegisteredEventListener` (módulo `users`) cria a conta na **mesma transação**, e o `auth` relê a conta para emitir os tokens (§11). Se a conta não existir após a publicação, o registro falha e nenhum token é emitido.
- Dois registros simultâneos com o mesmo e-mail: a corrida é fechada pela constraint UNIQUE, que o `auth` converte em 409 `EMAIL_ALREADY_IN_USE`.

### `POST /auth/login`
- **Body**: `LoginRequest`
- **200 OK**: `AuthResponse`
- **401 Unauthorized**: credenciais inválidas (`INVALID_CREDENTIALS`) — e-mail inexistente, senha incorreta ou conta inativa (`status != ACTIVE`), **sempre com a mesma mensagem** (evita enumeração, §6.8)
- **429 Too Many Requests**: limite de tentativas por IP (`RATE_LIMITED`)
- Rate limiting: 10 tentativas / minuto por IP, consumido **antes** da checagem de credenciais (protege o BCrypt contra força bruta)
- O e-mail recebido passa pela mesma normalização do registro (§6.5) antes da consulta.

### `POST /auth/refresh`
- **Body**: `RefreshRequest`
- **200 OK**: novo `AuthResponse` (tokens rotacionados)
- **401 Unauthorized**: token inválido, expirado ou revogado, ou conta inativa (§6.9) (`INVALID_REFRESH_TOKEN`); nenhum token novo é emitido, e a resposta não distingue o motivo
- O token apresentado é revogado na hora e um novo é emitido; reutilizar o antigo depois disso falha com 401 (limita o uso de um token roubado).

### `POST /auth/logout`
- **Header**: `Authorization: Bearer <accessToken>`
- **Body**: `RefreshRequest`
- **204 No Content**
- **401 Unauthorized**: não autenticado
- Revoga o refresh token apresentado. Idempotente: token desconhecido ou já revogado também responde 204.

### `GET /auth/me`
- **Header**: `Authorization: Bearer <accessToken>`
- **200 OK**: `UserSummaryResponse`
- **401 Unauthorized**: não autenticado (§7), ou access token válido de uma conta que não existe mais, por exemplo excluída, ou que está inativa (§6.9) (`INVALID_TOKEN`): a conta não é reconhecida.

---

## 6. Regras de negócio

1. **Senha**: armazenar apenas o hash BCrypt (`strength = 12`). Nunca logar ou expor.
2. **Access token**: JWT assinado com HS256, TTL 15 minutos. Payload: `sub` (userId), `iat`, `exp`. O segredo de assinatura vem da variável de ambiente `JWT_SECRET` (`app.jwt.secret`) e não tem valor padrão: a aplicação não sobe com ele ausente, em branco, com menos de 32 bytes (mínimo do HS256) ou igual ao valor de exemplo público `dev-only-jwt-secret-not-for-production-0123456789`.
3. **Refresh token**: string aleatória (UUID v4 ou `SecureRandom` 32 bytes → hex). Armazenar apenas o SHA-256 no banco. TTL 7 dias.
4. **Rotação de refresh token**: a cada `/refresh`, o token antigo é revogado e um novo par é emitido.
5. **E-mail único**: verificado na camada de serviço com exceção `EmailAlreadyInUseException` → 409. O e-mail é **normalizado** (minúsculas, sem espaços nas pontas) antes de ser verificado, gravado ou consultado — a mesma normalização no registro e no login.
6. **Expiração**: tokens expirados retornam 401; refresh expirado exige novo login.
7. **Logout**: revoga o refresh token específico. O access token permanece válido até expirar (TTL curto mitiga isso).
8. Nunca expor detalhes de qual campo falhou em erro de autenticação (evitar enumeração de e-mails). `InvalidCredentialsException` tem mensagem única para os três casos: e-mail inexistente, senha errada e conta inativa.
9. **Conta inativa**: com `status != ACTIVE` (SUSPENDED/DELETED), a conta não obtém tokens novos — `/auth/login` (mesmo com a senha correta) e `/auth/refresh` respondem 401 — nem é reconhecida em `/auth/me` (401). Access tokens já emitidos continuam valendo nas demais rotas até expirar (no máximo 15 minutos): o filtro JWT não consulta a conta. Todo fluxo que suspender uma conta deve revogar os refresh tokens dela. O `users` expõe a condição como o flag `active` das projeções de `users/api`; o `auth` não conhece o vocabulário de status do `users`.

---

## 7. Configuração de segurança

Localização: `com.auxiliocasamento.auth.infrastructure.SecurityConfig`

```
Endpoints públicos (permitAll):
  POST /api/v1/auth/register
  POST /api/v1/auth/login
  POST /api/v1/auth/refresh
  GET    /api/v1/rsvp/{token}
  POST   /api/v1/rsvp/{token}
  GET    /api/v1/registry/public/{token}
  POST   /api/v1/registry/public/{token}/items/{itemId}/reserve
  DELETE /api/v1/registry/public/{token}/items/{itemId}/reserve
  GET    /actuator/health          (healthcheck do container Docker — ver infra/compose)

Endpoints autenticados:
  Tudo mais em /api/v1/**

Negados a qualquer chamador (401 sem token, 403 com token):
  Demais rotas em /actuator/**

CORS: origins configuradas via env CORS_ALLOWED_ORIGINS
CSRF: desabilitado (stateless/JWT)
Session: STATELESS
```

A liberação anônima de RSVP e lista de presentes vale por **método e caminho exatos**; `{token}` e `{itemId}` são um único segmento. Qualquer outro método ou caminho, mesmo sob esses prefixos, exige Bearer (o preflight `OPTIONS` segue a configuração de CORS). A página web de confirmação continua em `/rsvp/:token` (`frontend.md` §4) e não é rota da API.

**Actuator**: `GET /actuator/health` é anônimo e responde apenas o estado agregado (`status`), sem detalhes de componentes, com ou sem token. As demais rotas do Actuator (`/actuator`, `/actuator/info`, `/actuator/prometheus` e os subcaminhos de `/actuator/health`) não são servidas a ninguém pela porta da API: sem token respondem 401 `UNAUTHORIZED` e, com access token válido, 403 `FORBIDDEN`.

**401 e 403 da cadeia de filtros** não passam pelo `GlobalExceptionHandler`: são formatados por `JsonAuthenticationEntryPoint` (401 `UNAUTHORIZED`) e `JsonAccessDeniedHandler` (403 `FORBIDDEN`) no envelope padrão (`api.md` §3). Quando um token foi apresentado mas é inválido ou expirado, o filtro JWT registra o motivo no atributo de requisição `auth.error` e a mensagem do 401 o informa; sem token, a mensagem é genérica.

**Documentação OpenAPI**: `/swagger-ui.html`, `/swagger-ui/**`, `/v3/api-docs` e `/v3/api-docs/**` não exigem token. Com `SPRINGDOC_ENABLED=true` são servidos a anônimos; caso contrário respondem 404 `NOT_FOUND` (`api.md` §12). Isso não torna pública nenhuma outra rota.

---

## 8. Estrutura de pacotes

Pacotes sob `com.auxiliocasamento.auth`:

| Pacote | Conteúdo |
|---|---|
| `api` | `AuthController` e o `package-info.java` do pacote |
| `application` | Casos de uso (`AuthService`), `JwtService`, `RefreshTokenService` e exceções de domínio (§9) |
| `domain` | `RefreshToken`, `RefreshTokenRepository` e `Role` |
| `infrastructure` | `SecurityConfig`, filtro JWT, handlers JSON de 401/403 e `RateLimiter` |
| `dto` | DTOs da §4 |

> `RefreshTokenRepository` fica em `domain/`, o mesmo padrão do módulo `users` (`UserRepository` em `domain/`).
>
> Os handlers JSON de 401/403 vivem no `auth/infrastructure` porque dependem do atributo de requisição definido pelo filtro JWT; o envelope em si (`ErrorResponse`) é do `shared`.
>
> `auth/api/package-info.java` declara `@NamedInterface`: módulos *fechados* do Spring Modulith só expõem por padrão os tipos do pacote raiz (mesma regra de `users/api`). O principal `AuthenticatedUser` não fica no `auth`: pertence ao `shared` (`shared.md` §13, ADR-007).

---

## 9. Exceções de domínio

| Classe | Situação | HTTP | Código |
|--------|----------|------|--------|
| `EmailAlreadyInUseException` | E-mail já cadastrado | 409 | `EMAIL_ALREADY_IN_USE` |
| `InvalidCredentialsException` | Login inválido (mensagem única) | 401 | `INVALID_CREDENTIALS` |
| `InvalidRefreshTokenException` | Refresh inválido/expirado/revogado, ou de conta inativa | 401 | `INVALID_REFRESH_TOKEN` |
| `RateLimitExceededException` | Limite por IP em endpoint público: login 10/min e registro 5/min (`api.md` §8) | 429 | `RATE_LIMITED` |
| `InvalidTokenException` | Access token que não vale: JWT inválido ou expirado, ou conta que não existe mais ou está inativa (`/auth/me`) | 401 | `INVALID_TOKEN`; quando a recusa ocorre na cadeia de filtros, a resposta é `UNAUTHORIZED` (§7) |

> Todas estendem `shared.api.ApiException` (status + `code` declarados na própria exceção; a 429 carrega o header `Retry-After` com os segundos até a janela expirar): o `GlobalExceptionHandler` as mapeia para o envelope da API sem que o `shared` conheça os tipos do `auth` (spec `shared.md` §2).

---

## 10. Testes esperados

Convenção: `*IT` usa os serviços do Docker Compose (inclui `*ControllerIT`); `*Test` não usa (inclui slice `@WebMvcTest`, como `*ControllerTest`).

| Tipo | Cobertura mínima |
|------|-----------------|
| `AuthServiceTest` (unitário) | Registro (evento + tokens + normalização + rate limit), login (válido, senha errada, e-mail inexistente com mensagem igual, conta inativa, rate limit), refresh (rotação + token inválido + conta inativa), logout, me (ok + conta excluída + conta inativa), corrida de e-mail único |
| `AuthServiceIT` (integração, compose) | Fluxo ponta a ponta: register → login → me; duplicado → 409; rate limit 11ª tentativa → 429; refresh com reuso → 401; logout idempotente |
| `JwtServiceTest` (unitário) | Emissão, validação, expiração de tokens |
| `AuthControllerIT` (integração, compose) | Contrato HTTP de cada endpoint: 201 + `/me`, duplicado 409, validação 422, login 200/401, rate limit 429 (login e registro), refresh com reuso 401, logout 204/exige Bearer, `/me` sem token 401 |
| Módulo (`ApplicationModules.verify()`) | Sem dependências circulares |

---

## 11. Dependências inter-módulo

- **Produz**: o evento `UserRegisteredEvent` e, por requisição autenticada, o principal `AuthenticatedUser`, preenchido pelo filtro JWT. O tipo pertence ao `shared` (`shared.md` §13): os demais módulos obtêm o `userId` corrente sem depender do `auth` (ADR-007).
- **Consome**: a API pública `users/api` — `UserAuthApi` (credenciais/identidade para login, registro e `/auth/me`), `UserRegisteredEvent` e as projeções `UserCredentials`/`UserSummary`. O `auth` **nunca** acessa `users/domain`.
  > **Por que o evento é declarado em `users/api`**: com leitura de credenciais, a direção `auth → users` é inevitável; se o evento fosse declarado em `auth`, o listener em `users` criaria o sentido inverso e o Spring Modulith reprovaria o **ciclo** entre módulos fechados. Declarar o evento no módulo dono do agregado (DDD: descreve a criação de um `User`) mantém uma única direção de dependência. O `users` **não depende do `auth`**.
- **Publicação de `UserRegisteredEvent`**: o listener é síncrono, na transação do registro. O evento carrega `passwordHash`, portanto não pode usar publicação persistida (`shared.md` §12).
- **Tabela `users`** (módulo `users`): `auth` referencia `user_id` via FK nos refresh tokens; o acesso aos dados é pela API pública, não por entidades.
