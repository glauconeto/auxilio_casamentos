# Spec — Módulo `shared`

> Pacote: `com.auxiliocasamento.shared`
> Responsabilidade: utilitários transversais consumidos por todos os outros módulos. Não contém regras de negócio.

---

## 1. Responsabilidades

- Tratamento centralizado de exceções (`@RestControllerAdvice`).
- Classe padrão de resposta de erro (`ErrorResponse`) e base das exceções de domínio (`ApiException`).
- Paginação padronizada (`PageResponse<T>`).
- Rastreio de requisição (`X-Request-Id`, MDC) e logs estruturados.
- Mascaramento de PII.
- Interface de storage de arquivos.
- Principal do usuário autenticado (`AuthenticatedUser`, §13).
- Infraestrutura de publicação de eventos (tabela `event_publication`, §12).
- Rate limiting de endpoints públicos por IP (`RateLimiter`, janela fixa no Redis — `api.md` §8).

---

## 2. Tratamento de exceções

### `GlobalExceptionHandler`

Localização: `com.auxiliocasamento.shared.api.GlobalExceptionHandler`

Captura exceções e retorna sempre o envelope `ErrorResponse`:

```java
record ErrorResponse(
    ErrorDetail error
) {}

record ErrorDetail(
    String code,       // ex.: EMAIL_ALREADY_IN_USE
    String message,    // mensagem legível ao humano
    Object details     // campo com detalhes adicionais (pode ser lista de erros de validação)
) {}
```

| Exceção capturada | Código de erro | HTTP |
|---|---|---|
| `MethodArgumentNotValidException` | `VALIDATION_ERROR` | 422 |
| `ConstraintViolationException` | `VALIDATION_ERROR` | 422 |
| `HttpMessageNotReadableException` | `MALFORMED_REQUEST` | 400 |
| `MethodArgumentTypeMismatchException` (parâmetro de query ou de caminho com tipo inválido, ex.: `page=abc`, UUID malformado) | `MALFORMED_REQUEST` | 400 |
| `MissingServletRequestPartException` / `MissingServletRequestParameterException` (parte de `multipart` ou parâmetro obrigatório ausente) | `MALFORMED_REQUEST` | 400 |
| `HttpRequestMethodNotSupportedException` | `METHOD_NOT_ALLOWED` | 405 |
| `MaxUploadSizeExceededException` (arquivo ou corpo `multipart` acima do limite) | `PAYLOAD_TOO_LARGE` | 413 |
| `HttpMediaTypeNotSupportedException` (`Content-Type` que a rota não aceita) | `UNSUPPORTED_MEDIA_TYPE` | 415 |
| `NoHandlerFoundException` / `NoResourceFoundException` | `NOT_FOUND` | 404 |
| `AccessDeniedException` (Spring Security) | `FORBIDDEN` | 403 |
| `AuthenticationException` (Spring Security) | `UNAUTHORIZED` | 401 |
| Qualquer `RuntimeException` não mapeada | `INTERNAL_ERROR` | 500 |

**Caractere nulo**: o texto recebido pela API não pode conter o caractere nulo (U+0000), que o banco não armazena. Em campo de texto de corpo JSON, ou em parâmetro de query ou de formulário, ele responde 400 `MALFORMED_REQUEST` e nada é gravado. No caminho da URL, a requisição é recusada com 400 pelo servidor HTTP antes de chegar à aplicação, sem o envelope de erro.

**Exceções de domínio**: cada módulo estende `shared.api.ApiException` — uma classe abstrata que carrega `status` + `code`, **headers opcionais de resposta** (usados pelo `auth` para o `Retry-After` de 429, spec `api.md` §8) e **`details` opcionais**, devolvidos em `error.details` quando presentes — e o `@ExceptionHandler(ApiException.class)` as mapeia genericamente para o envelope. Assim o `shared` conhece o **contrato** (envelope + headers), nunca os tipos dos módulos de negócio (ex.: `EmailAlreadyInUseException` do `auth` → 409 `EMAIL_ALREADY_IN_USE`).

**401/403 vindos da cadeia de filtros do Spring Security** nunca chegam ao advice — são formatados pelo módulo `auth` com o mesmo envelope (`auth.md` §7).

#### Exemplo de resposta de validação (422)

```json
{
  "error": {
    "code": "VALIDATION_ERROR",
    "message": "Requisição inválida",
    "details": [
      { "field": "email", "message": "must be a well-formed email address" },
      { "field": "password", "message": "size must be between 8 and 128" }
    ]
  }
}
```

---

## 3. Paginação padronizada

Parâmetros, limites, envelope e a escolha entre listagem paginada ou array são definidos em `api.md` (§3 e §4). O `shared` fornece os tipos que produzem o envelope e a validação do limite.

### `PageResponse<T>`

```java
// com.auxiliocasamento.shared.dto.PageResponse
record PageResponse<T>(
    List<T> data,
    PageMeta meta          // campos do `meta` de api.md §3
) {}
```

#### Utilitário de conversão

```java
// em PageResponse
public static <T> PageResponse<T> of(Page<T> page) { ... }
```

Uso nos controllers de listagens paginadas:
```java
return ResponseEntity.ok(PageResponse.of(service.list(pageable)));
```

O limite máximo de `size` (`api.md` §4) é imposto por validação explícita no `shared`: um valor acima dele responde 400 `MAX_PAGE_SIZE_EXCEEDED`, sem truncamento silencioso. A mesma validação recusa os demais parâmetros inválidos de `api.md` §4 (400 `MALFORMED_REQUEST`) e recebe, de cada listagem, os campos de `sort` permitidos e a ordenação padrão.

---

## 4. Storage (upload de arquivos)

### Interface `StorageService`

```java
// com.auxiliocasamento.shared.infrastructure.storage.StorageService
public interface StorageService {
    String upload(String folder, String filename, InputStream content, String contentType);
    void delete(String url);
    String getSignedUrl(String url, Duration expiry);
}
```

- `folder`: escopo do arquivo, ex. `receipts`, `contracts`, `avatars`.
- `upload` retorna a URL pública ou o path relativo do arquivo, conforme configuração.
- Os módulos de negócio dependem apenas da interface. Fluxo de upload, provedor, configuração e implementações são definidos pela feature que primeiro usar o storage.

Uma implementação em disco local, se existir, é só para desenvolvimento e não pode ser usada em produção.

---

## 5. Logging estruturado (MDC)

### `RequestLoggingFilter`

Popula o MDC em cada requisição HTTP:

| Chave MDC | Origem |
|-----------|--------|
| `requestId` | Header `X-Request-Id` ou UUID gerado |
| `userId` | Extraído do JWT (após autenticação) |
| `eventId` | Header `X-Event-Id` (opcional, quando o contexto é conhecido) |
| `method` | HTTP method |
| `path` | URI |

Logs de entrada/saída de request (nível `DEBUG`) incluem esses campos automaticamente.

### Formato de log (JSON — produção)

```json
{
  "timestamp": "2026-11-27T19:50:00.000Z",
  "level": "INFO",
  "logger": "c.a.guests.application.GuestService",
  "message": "RSVP submitted",
  "requestId": "b3c1a2d4-...",
  "userId": "9f1e2a3b-...",
  "eventId": "4c5d6e7f-..."
}
```

Configuração com Logback + `logstash-logback-encoder` em `logback-spring.xml`.

---

## 6. Validações customizadas

O `shared` não define validações customizadas: usar Jakarta Bean Validation (ex.: `@Digits` para casas decimais de valores monetários, `@FutureOrPresent` para datas) e o tipo `UUID` para identificadores.

---

## 7. Utilitários

### `PiiMasker`

```java
// com.auxiliocasamento.shared.util.PiiMasker
public class PiiMasker {
    public static String maskEmail(String email);   // j***@gmail.com
    public static String maskPhone(String phone);   // (**) *****-1234
}
```

Usado em logs e mensagens de erro para nunca expor PII.

---

## 8. Constantes

O `shared` não define classe de constantes. Os valores têm dono nas specs: base path e paginação em `api.md` §1 e §4; custo do BCrypt em `auth.md` §6.

---

## 9. Estrutura de pacotes

Pacotes sob `com.auxiliocasamento.shared`:

| Pacote | Conteúdo |
|---|---|
| `api` | `GlobalExceptionHandler`, `ApiException` (§2) e `RequestLoggingFilter` (§5) |
| `dto` | `ErrorResponse`, `ErrorDetail`, `PageResponse`, `PageMeta` |
| `infrastructure` | `RateLimiter` (rate limiting por IP, `api.md` §8) |
| `infrastructure.storage` | `StorageService` e suas implementações (§4) |
| `util` | `PiiMasker` |
| `config` | Beans transversais, como o `PasswordEncoder` (BCrypt, `auth.md` §6) |
| `security` | `AuthenticatedUser` (§13) |

O Spring Modulith só permite que outros módulos acessem os tipos **expostos** de um módulo. Módulos *fechados* expõem por padrão apenas os tipos do **pacote raiz** — subpacotes (como `api/`) precisam de `@NamedInterface` no `package-info.java`. Como `shared` é consumido por **todos** os módulos em vários pacotes, ele é declarado como módulo **aberto** no `package-info.java`:

```java
@ApplicationModule(type = ApplicationModule.Type.OPEN, displayName = "Shared")
package com.auxiliocasamento.shared;
```

Sem isso, `ApplicationModules.verify()` falha (ex.: `auth` dependendo de `shared.dto.ErrorResponse`). Módulos abertos não escondem internals e ficam fora da detecção de ciclos — adequado para uma base de utilitários. `shared` **não depende** de nenhum módulo de negócio.

---

## 10. Dependências inter-módulo

- **Consumido por todos os módulos**: `GlobalExceptionHandler`, `ApiException`, `ErrorResponse`, `PageResponse`, `StorageService`, `PiiMasker`, `AuthenticatedUser`.
- **Não depende de nenhum outro módulo**: regra de Spring Modulith — `shared` está na base da hierarquia e nunca importa módulos de negócio.

---

## 11. Testes esperados

Convenção: `*IT` usa os serviços do Docker Compose; `*Test` não usa (inclui slice `@WebMvcTest`, como `*ControllerTest`).

| Tipo | Cobertura mínima |
|------|-----------------|
| `GlobalExceptionHandlerTest` | Mapeamento de cada tipo de exceção para HTTP + envelope |
| `PageResponseTest` | Conversão de `Page<T>` para `PageResponse<T>` |
| Limite de paginação (contrato HTTP) | `size` acima do máximo → 400 `MAX_PAGE_SIZE_EXCEEDED` |
| `PiiMaskerTest` | Mascaramento de e-mail e telefone |
| `AuthenticatedUserTest` | Leitura do usuário corrente com e sem autenticação no contexto |
| Storage (`*IT`) | Upload e delete contra um emulador S3 executado pelo Compose, incluído quando o storage for implementado |

---

## 12. Tabela de infraestrutura `event_publication`

O `shared` é dono da tabela `event_publication`, o registro de publicações de eventos do Spring Modulith (`JpaEventPublication`). Ela precisa existir no schema porque o Hibernate roda com `ddl-auto: validate`.

| Campo | Tipo | Restrições |
|---|---|---|
| `id` | UUID | chave primária |
| `event_type` | texto (máx. 255) | opcional |
| `listener_id` | texto (máx. 255) | obrigatório |
| `publication_date` | data/hora | obrigatório |
| `serialized_event` | texto | obrigatório; o evento serializado |
| `completion_date` | data/hora | opcional; nulo = publicação não concluída; indexado |

- Um listener transacional do Modulith (`@ApplicationModuleListener` ou `@TransactionalEventListener`) faz o evento ser serializado nesta tabela.
- **Eventos que carregam segredo não podem usar publicação persistida**: é o caso de `UserRegisteredEvent`, que carrega `passwordHash`. Todos os seus listeners são síncronos (`@EventListener`).

---

## 13. Principal do usuário autenticado

```java
// com.auxiliocasamento.shared.security.AuthenticatedUser
public record AuthenticatedUser(UUID id) {
    public static AuthenticatedUser current() { ... }
    public static UUID currentUserId() { ... }
}
```

- O filtro JWT do `auth` autentica a requisição com este principal; `id` é o `sub` do access token.
- Sem usuário autenticado no contexto de segurança, `current()` e `currentUserId()` lançam `IllegalStateException`.
- O papel (RBAC) não faz parte do principal: pertence à participação em cada evento (`auth.md` §2).
- Todo módulo obtém o usuário autenticado por este tipo; o `users` não depende do `auth` (ADR-007).
