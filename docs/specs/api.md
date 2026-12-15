# Spec — API (Contratos Gerais)

> Este documento define as convenções que se aplicam a **todos** os endpoints da API REST do Auxílio ao Casamento.
> Cada spec de módulo parte destas regras e as estende quando necessário.

---

## 1. Base

- **Base path**: `/api/v1`
- **Content-Type**: `application/json` (requisição e resposta)
- **Encoding**: UTF-8
- **Protocolo**: HTTPS em produção; HTTP aceito apenas em desenvolvimento local

---

## 2. Autenticação

- **Mecanismo**: Bearer token (JWT) no header `Authorization`
  ```
  Authorization: Bearer <accessToken>
  ```
- **Access token**: JWT curto (TTL 15 min), assinado com HS256
- **Refresh token**: opaco, TTL 7 dias, rotacionado a cada uso
- Endpoints públicos (RSVP, lista de presentes) não exigem token; usam tokens de URL opacos

---

## 3. Envelope de resposta

### Sucesso com dados

Respostas com corpo retornam o recurso diretamente (sem envelope extra):

```json
{ "id": "...", "name": "...", ... }
```

### Sucesso paginado

```json
{
  "data": [ { ... }, { ... } ],
  "meta": {
    "page": 0,
    "size": 20,
    "total": 143,
    "totalPages": 8,
    "hasNext": true,
    "hasPrevious": false
  }
}
```

### Sem conteúdo

Operações sem corpo de resposta retornam **204 No Content** (ex.: DELETE, logout).

### Erro

**Sempre** o envelope abaixo, independente do módulo:

```json
{
  "error": {
    "code": "SNAKE_UPPER_CASE",
    "message": "Descrição legível ao humano",
    "details": null
  }
}
```

`details` é `null` na maioria dos casos. Em erros de validação (422), é um array:

```json
{
  "error": {
    "code": "VALIDATION_ERROR",
    "message": "Requisição inválida",
    "details": [
      { "field": "email", "message": "must be a well-formed email address" },
      { "field": "name",  "message": "must not be blank" }
    ]
  }
}
```

---

## 4. Paginação

Endpoints de listagem são **paginados salvo indicação na spec do módulo**. Cada spec marca cada endpoint de listagem como **paginado** ou **array**: paginam-se as coleções que crescem; as listas simples retornam o array JSON diretamente.

Esta seção e o envelope da seção 3 são a fonte única do formato de paginação. Um endpoint paginado aceita os parâmetros de query abaixo e retorna o envelope paginado, com os seis campos de `meta`.

| Parâmetro | Tipo | Padrão | Máximo | Descrição |
|-----------|------|--------|--------|-----------|
| `page` | `int` | `0` | — | Página (zero-indexed) |
| `size` | `int` | `20` | `100` | Itens por página |
| `sort` | `string` | varia por recurso | — | `campo,direção` ex.: `name,asc` |

`size > 100` retorna 400 com `code: MAX_PAGE_SIZE_EXCEEDED`. A rejeição exige validação explícita: o `Pageable` padrão do Spring não a faz.

`sort` pode se repetir; cada ocorrência é `campo` ou `campo,direção`, com direção `asc` ou `desc` (omitida, vale `asc`). A spec do módulo lista os campos aceitos e a ordenação padrão de cada listagem.

Respondem 400 `MALFORMED_REQUEST`, sem aplicar valor padrão em silêncio: `page` negativo, `size` menor que 1, `page` ou `size` que não sejam inteiros, e `sort` com campo fora da lista do recurso ou direção diferente de `asc`/`desc`.

---

## 5. Códigos HTTP

| Situação | Código |
|----------|--------|
| Leitura com dados | 200 OK |
| Criação | 201 Created |
| Sem corpo (DELETE, logout) | 204 No Content |
| Requisição malformada | 400 Bad Request |
| Não autenticado | 401 Unauthorized |
| Sem permissão | 403 Forbidden |
| Recurso não encontrado | 404 Not Found |
| Método não permitido | 405 Method Not Allowed |
| Conflito de estado | 409 Conflict |
| Arquivo ou corpo acima do limite | 413 Payload Too Large |
| `Content-Type` não suportado pela rota | 415 Unsupported Media Type |
| Erro de validação de DTO | 422 Unprocessable Entity |
| Muitas requisições | 429 Too Many Requests |
| Erro interno | 500 Internal Server Error |

---

## 6. Códigos de erro de aplicação

Códigos `SNAKE_UPPER_CASE` retornados em `error.code`. Lista não exaustiva — cada módulo define os seus; os abaixo são globais.

| Código | HTTP | Origem |
|--------|------|--------|
| `VALIDATION_ERROR` | 422 | `shared` |
| `MALFORMED_REQUEST` | 400 | `shared` |
| `NOT_FOUND` | 404 | `shared` |
| `METHOD_NOT_ALLOWED` | 405 | `shared` |
| `UNAUTHORIZED` | 401 | `shared` / `auth` |
| `FORBIDDEN` | 403 | `shared` / `events` |
| `INTERNAL_ERROR` | 500 | `shared` |
| `MAX_PAGE_SIZE_EXCEEDED` | 400 | `shared` |
| `PAYLOAD_TOO_LARGE` | 413 | `shared` |
| `UNSUPPORTED_MEDIA_TYPE` | 415 | `shared` |
| `EMAIL_ALREADY_IN_USE` | 409 | `auth` |
| `INVALID_CREDENTIALS` | 401 | `auth` |
| `INVALID_REFRESH_TOKEN` | 401 | `auth` |
| `INVALID_TOKEN` | 401 | `auth` / `users` / `events` |
| `RATE_LIMITED` | 429 | `auth` |
| `ITEM_ALREADY_RESERVED` | 409 | `registry` |
| `INVALID_RSVP_TOKEN` | 401 | `guests` |
| `COMPANIONS_EXCEEDED` | 422 | `guests` |
| `ACCOUNT_OWNS_EVENTS` | 409 | `users` |
| `EVENT_NOT_FOUND` | 404 | `events` |
| `NOT_EVENT_OWNER` | 403 | `events` |
| `INVITE_NOT_FOUND` | 404 | `events` |
| `ALREADY_MEMBER` | 409 | `events` |
| `EVENT_FULL` | 409 | `events` |
| `LAST_MEMBER` | 409 | `events` |
| `BUDGET_CATEGORY_HAS_EXPENSES` | 409 | `budget` |
| `TASK_DONE_IMMUTABLE` | 409 | `tasks` |

---

## 7. Tipos de dados

| Tipo | Formato | Exemplo |
|------|---------|---------|
| Texto | UTF-8, sem o caractere nulo (U+0000): com ele, 400 `MALFORMED_REQUEST` (`shared.md` §2) | `"Ana Maria"` |
| Data | ISO-8601 sem hora (`LocalDate`) | `"2027-06-14"` |
| Data e hora | ISO-8601 UTC (`Instant`) | `"2027-06-14T19:00:00Z"` |
| Valor monetário | `BigDecimal` como número JSON | `12500.00` |
| Identificadores | UUID v4 string | `"9f1e2a3b-..."` |
| Booleano | `true` / `false` | — |
| Enumerações | `SNAKE_UPPER_CASE` string | `"IN_PROGRESS"` |

Nunca retornar `null` em campos obrigatórios — usar o tipo correto ou omitir o campo.

---

## 8. Rate limiting

| Endpoint | Limite | Janela |
|----------|--------|--------|
| `POST /auth/login` | 10 req | 1 min por IP |
| `POST /auth/register` | 5 req | 1 min por IP |
| `POST /rsvp/:token` | 5 req | 1 min por IP |
| `POST /registry/public/:token/items/:id/reserve` | 10 req | 1 min por IP |
| Demais endpoints autenticados | 300 req | 1 min por usuário |

`POST /auth/login` e `POST /auth/register` usam janela fixa por IP, contada no Redis, com limites configuráveis em `app.security.rate-limits` (ver `auth.md` §5).

Resposta ao exceder: **429 Too Many Requests** com header `Retry-After: <segundos>`.

---

## 9. CORS

Origens permitidas configuradas via env `CORS_ALLOWED_ORIGINS` (lista separada por vírgula).

```yaml
# application.yml
app:
  cors:
    allowed-origins: ${CORS_ALLOWED_ORIGINS:http://localhost:5173}
```

Métodos permitidos: `GET, POST, PUT, PATCH, DELETE, OPTIONS`.
Headers: `Authorization, Content-Type, X-Request-Id`.

---

## 10. Headers customizados

| Header | Direção | Descrição |
|--------|---------|-----------|
| `X-Request-Id` | Request / Response | Correlação de logs. Gerado pelo cliente ou pelo servidor se ausente |
| `X-Event-Id` | Request (opcional) | Contexto do evento para MDC de logs |
| `Retry-After` | Response (429) | Segundos até liberar nova tentativa |

---

## 11. Versionamento

- Versão atual: `v1` (`/api/v1`).
- Mudanças **breaking** (remoção de campo, mudança de tipo, alteração de semântica) exigem nova versão `/api/v2`.
- Mudanças não-breaking (adição de campo opcional, novo endpoint) podem ser feitas na versão corrente.
- Versões antigas ficam ativas por no mínimo 6 meses após anúncio de deprecação.

---

## 12. Documentação OpenAPI

- Spec disponível em: `GET /v3/api-docs`
- Swagger UI em: `GET /swagger-ui.html`
- Disponibilidade: a spec e a UI são servidas, **sem autenticação**, somente quando a variável de ambiente `SPRINGDOC_ENABLED` é `true`. O padrão é `false`; ela é ligada no ambiente de desenvolvimento e fica desligada em produção. Desabilitadas, `/swagger-ui.html`, `/swagger-ui/**`, `/v3/api-docs` e `/v3/api-docs/**` respondem 404 `NOT_FOUND`, com ou sem token.
- Controllers anotados com `@Tag` e `@Operation`.
- DTOs anotados com `@Schema(description = "...", example = "...")`.
- Respostas documentadas com `@ApiResponse` para todos os códigos HTTP relevantes.

---

## 13. Checklist de um novo endpoint

Antes de considerar um endpoint pronto:

- [ ] DTO de entrada com anotações Jakarta Validation
- [ ] DTO de saída (nunca expor entidade JPA)
- [ ] Autorização verificada (papel mínimo documentado na spec do módulo)
- [ ] Se for listagem: marcada como paginada ou array na spec do módulo; se paginada, `Pageable` e as regras da seção 4
- [ ] Resposta de erro mapeada em `GlobalExceptionHandler`
- [ ] `@Operation` e `@ApiResponse` no controller
- [ ] Teste de contrato HTTP cobrindo happy path + principais erros: `*ControllerTest` (slice `@WebMvcTest`, sem o Compose) ou `*ControllerIT` (contra o Compose)
- [ ] Rate limiting aplicado se endpoint público
