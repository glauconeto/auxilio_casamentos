# Spec — Módulo `shared`

> Pacote: `com.auxiliocasamento.shared`
> Responsabilidade: utilitários transversais consumidos por todos os outros módulos. Não contém regras de negócio.

---

## 1. Responsabilidades

- Tratamento centralizado de exceções (`@RestControllerAdvice`).
- Classe padrão de resposta de erro (`ErrorResponse`).
- Paginação padronizada (`PageResponse<T>`).
- Upload de arquivos para object storage (S3/R2).
- Utilitários de data/hora, strings e UUID.
- Constantes globais e anotações de validação customizadas.
- Configuração de logs estruturados (MDC).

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
| `HttpRequestMethodNotSupportedException` | `METHOD_NOT_ALLOWED` | 405 |
| `NoHandlerFoundException` / `NoResourceFoundException` | `NOT_FOUND` | 404 |
| `AccessDeniedException` (Spring Security) | `FORBIDDEN` | 403 |
| `AuthenticationException` (Spring Security) | `UNAUTHORIZED` | 401 |
| Qualquer `RuntimeException` não mapeada | `INTERNAL_ERROR` | 500 |

> **Exceções de domínio (Etapa 3, headers na Etapa 4)**: cada módulo estende `shared.api.ApiException` — uma classe abstrata que carrega `status` + `code` e **headers opcionais de resposta** (usados pelo `auth` para o `Retry-After` de 429, spec `api.md` §8) — e o `@ExceptionHandler(ApiException.class)` as mapeia genericamente. Assim o `shared` conhece o **contrato** (envelope + headers), nunca os tipos dos módulos de negócio (ex.: `EmailAlreadyInUseException` do `auth` → 409 `EMAIL_ALREADY_IN_USE`).
>
> **Implementado**: `com.auxiliocasamento.shared.api.GlobalExceptionHandler` (Etapa 2 do auth; mapeamento de `ApiException` na Etapa 3).
>
> **401/403 vinda da cadeia de filtros do Spring Security** nunca chegam ao advice — são formatados por `JsonAuthenticationEntryPoint` / `JsonAccessDeniedHandler` (módulo `auth`) com o mesmo envelope. O filtro JWT registra o motivo do 401 no atributo `auth.error`, e o entry point o usa na mensagem.

#### Exemplo de resposta de validação (422)

```json
{
  "error": {
    "code": "VALIDATION_ERROR",
    "message": "Requisição inválida",
    "details": [
      { "field": "email", "message": "must be a well-formed email address" },
      { "field": "password", "message": "size must be between 8 and 72" }
    ]
  }
}
```

---

## 3. Paginação padronizada

### `PageResponse<T>`

```java
record PageResponse<T>(
    List<T> data,
    PageMeta meta
) {}

record PageMeta(
    int page,
    int size,
    long total,
    int totalPages,
    boolean hasNext,
    boolean hasPrevious
) {}
```

#### Utilitário de conversão

```java
// com.auxiliocasamento.shared.dto.PageResponse
public static <T> PageResponse<T> of(Page<T> page) { ... }
```

Uso em qualquer controller:
```java
return ResponseEntity.ok(PageResponse.of(service.list(pageable)));
```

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

### Implementação `S3StorageService`

- Usa AWS SDK v2 (ou Cloudflare R2 via endpoint compatível).
- Configurado via env: `STORAGE_BUCKET`, `STORAGE_REGION`, `STORAGE_ENDPOINT` (para R2).
- `folder`: escopo do arquivo, ex. `receipts`, `contracts`, `avatars`.
- Retorna a URL pública ou o path relativo (configurável por env `STORAGE_PUBLIC_BASE_URL`).

### Configuração (`application.yml`)

```yaml
app:
  storage:
    provider: s3           # s3 | r2 | local (dev)
    bucket: ${STORAGE_BUCKET:auxilio-casamento-dev}
    region: ${STORAGE_REGION:us-east-1}
    endpoint: ${STORAGE_ENDPOINT:}      # vazio = AWS padrão
    public-base-url: ${STORAGE_PUBLIC_BASE_URL:}
```

### Implementação local (dev)

`LocalStorageService` salva em `./uploads/` e serve via endpoint estático. Apenas para desenvolvimento — não usar em produção.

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

### `@ValidUUID`

Valida que uma `String` é um UUID v4 válido. Usada em DTOs que recebem IDs como string.

### `@FutureOrPresentDate`

Valida que uma `LocalDate` não é anterior a hoje. Usada em datas de eventos e tarefas.

### `@DecimalScale(max = 2)`

Valida que um `BigDecimal` tem no máximo 2 casas decimais. Usada em valores monetários.

---

## 7. Utilitários

### `TokenGenerator`

```java
// com.auxiliocasamento.shared.util.TokenGenerator
public class TokenGenerator {
    public static String generateOpaque(int bytes);   // hex de N bytes via SecureRandom
    public static String generateUuid();              // UUID.randomUUID().toString()
}
```

### `PiiMasker`

```java
public class PiiMasker {
    public static String maskEmail(String email);   // j***@gmail.com
    public static String maskPhone(String phone);   // (**) *****-1234
}
```

Usado em logs e mensagens de erro para nunca expor PII.

---

## 8. Constantes

```java
// com.auxiliocasamento.shared.Constants
public final class Constants {
    public static final String API_V1 = "/api/v1";
    public static final int DEFAULT_PAGE_SIZE = 20;
    public static final int MAX_PAGE_SIZE = 100;
    public static final int BCRYPT_STRENGTH = 12;
}
```

---

## 9. Estrutura de pacotes

```
com.auxiliocasamento.shared/
  package-info.java              # @ApplicationModule(type = Type.OPEN) — ver nota abaixo
  api/
    GlobalExceptionHandler.java
    ApiException.java              # base das exceções de domínio (Etapa 3; headers opcionais na Etapa 4) — ver §2
    RequestLoggingFilter.java    # pendente
  dto/
    ErrorResponse.java
    ErrorDetail.java
    PageResponse.java
    PageMeta.java
  infrastructure/
    storage/
      StorageService.java          # interface
      S3StorageService.java
      LocalStorageService.java
  util/
    TokenGenerator.java
    PiiMasker.java
  validation/
    ValidUUID.java
    ValidUUIDValidator.java
    FutureOrPresentDate.java
    FutureOrPresentDateValidator.java
    DecimalScale.java
    DecimalScaleValidator.java
  Constants.java
```

> **Nota (Etapa 2, corrigida na Etapa 3)**: o Spring Modulith só permite que outros módulos acessem os tipos **expostos** de um módulo. Módulos *fechados* expõem por padrão apenas os tipos do **pacote raiz** — subpacotes (como `api/`) precisam de `@NamedInterface` no `package-info.java` (ver `users.md` §8). Como `shared` é consumido por **todos** os módulos em vários pacotes (`dto`, `util`, `storage`, `validation`), ele é declarado como módulo **aberto** no `package-info.java`:
>
> ```java
> @ApplicationModule(type = ApplicationModule.Type.OPEN, displayName = "Shared")
> package com.auxiliocasamento.shared;
> ```
>
> Sem isso, `ApplicationModules.verify()` falha (ex.: `auth` dependendo de `shared.dto.ErrorResponse`). Módulos abertos não escondem internals e ficam fora da detecção de ciclos — adequado para uma base de utilitários. `shared` continua **não dependendo** de nenhum módulo de negócio.

---

## 10. Dependências inter-módulo

- **Consumido por todos os módulos**: `GlobalExceptionHandler`, `PageResponse`, `StorageService`, utilitários.
- **Não depende de nenhum outro módulo**: regra de Spring Modulith — `shared` está na base da hierarquia e nunca importa módulos de negócio.

---

## 11. Testes esperados

| Tipo | Cobertura mínima |
|------|-----------------|
| `GlobalExceptionHandlerTest` | Mapeamento de cada tipo de exceção para HTTP + envelope |
| `PageResponseTest` | Conversão de `Page<T>` para `PageResponse<T>` |
| `TokenGeneratorTest` | Aleatoriedade, comprimento, unicidade |
| `PiiMaskerTest` | Mascaramento de e-mail e telefone |
| `S3StorageServiceIT` | Upload/delete com Testcontainers (LocalStack) |
