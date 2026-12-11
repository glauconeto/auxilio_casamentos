# Feature: Convite e RSVP público por token

> Estado: entregue em 2026-12-11
> Tipo: feature
> Módulos: guests, shared, auth

## Problema e escopo

Depois de montar a lista, o casal precisa gerar o link de cada convidado e receber a confirmação de presença sem exigir conta. Esta fatia cobre o ciclo completo do convite: emissão do token, prévia pública, submissão com acompanhantes, transições de status e o limite de requisições por IP.

### Incluído

- `POST /api/v1/guests/{guestId}/invite`: token opaco de 32 bytes em hexadecimal (64 caracteres), guardado em texto plano, com expiração configurável.
- Validade padrão: data do casamento + 7 dias quando houver data; sem data, 7 dias a partir da emissão (`app.guests.rsvp-ttl-days`).
- `GET /api/v1/rsvp/{token}` público, sem gravar PII além do nome: prévia com nome, acompanhantes permitidos e data do casamento; status `SENT`/`PENDING` passa a `VIEWED`.
- `POST /api/v1/rsvp/{token}` público: upsert da resposta, `invite_status` → `RESPONDED`, validação de acompanhantes e token inválido/vencido com 401.
- Rate limiting de 5 req/min por IP no Redis, extraído para `shared` com o escopo `rsvp`.

### Fora

- Importação/exportação CSV, métricas e `GuestPublicApi` (fatia `guests-io-metrics`).
- Envio do convite por e-mail/WhatsApp: o casal copia o link.
- Notificação ao casal sobre o RSVP (módulo `notifications`).
- Whitelist de proxies confiáveis para `X-Forwarded-For` (dívida `rate-limit-proxy`).

## Referências

- Spec: [guests.md](../../specs/guests.md) §3, §4 e §5; [api.md](../../specs/api.md) §2, §5, §6 e §8; [events.md](../../specs/events.md) §9; [shared.md](../../specs/shared.md) §1 e §9; [auth.md](../../specs/auth.md) §5
- ADR: nenhum

## Critérios de aceite

- **AC-01** — `POST /api/v1/guests/{guestId}/invite` por membro responde 200 com `token` (64 caracteres hex de 32 bytes gerados com `SecureRandom`) e `expiresAt`; grava o token em texto plano, muda `invite_status` para `SENT` e expira em `weddingDate + 7 dias` quando a data existe, ou em 7 dias a partir da emissão (`app.guests.rsvp-ttl-days`) quando não existe; sem participação no evento responde 404 `EVENT_NOT_FOUND`.
- **AC-02** — `GET /api/v1/rsvp/{token}` é público e responde 200 com nome do convidado, `companionsAllowed` e data do casamento (nula quando ausente); se o status estava `SENT` ou `PENDING`, passa a `VIEWED`; token inexistente ou vencido responde 401 `INVALID_RSVP_TOKEN`.
- **AC-03** — `POST /api/v1/rsvp/{token}` é público e responde 200 com `RsvpResponse` (`attending`, `companionsCount`, `notes`, `respondedAt`), faz upsert — uma segunda submissão atualiza a mesma linha de `guest_rsvps` — e passa `invite_status` para `RESPONDED`.
- **AC-04** — `companions_count` maior que `companions_allowed` responde 422 `COMPANIONS_EXCEEDED` sem gravar nada; `attending` nulo responde 422 `VALIDATION_ERROR` e corpo malformado responde 400 `MALFORMED_REQUEST`.
- **AC-05** — `POST /api/v1/rsvp/{token}` consome 5 requisições por minuto por IP no Redis antes de validar o token; a sexta no mesmo IP responde 429 `RATE_LIMITED` com header `Retry-After`.
- **AC-06** — `RateLimiter` e `RateLimitExceededException` ficam em `shared`, com escopo `rsvp` configurável; `ApplicationModules.verify()` continua passando, sem dependência de `shared` para módulos de negócio.
- **AC-07** — `GET` e `POST /api/v1/rsvp/{token}` continuam anônimos na cadeia de segurança; com o controller presente, token desconhecido responde 401 `INVALID_RSVP_TOKEN` e nunca 401 `UNAUTHORIZED` da cadeia. Revoga: auth-public-routes.AV-01.

## Cenários

| ID | Ação | Resultado esperado | AC |
|---|---|---|---|
| AV-01 | Membro gera convite em evento com e sem `weddingDate` | 200 com token de 64 hex; status `SENT`; expiração 7 dias após a data ou após a emissão | AC-01 |
| AV-02 | Não membro gera convite de convidado alheio | 404 `EVENT_NOT_FOUND`, token permanece nulo | AC-01 |
| AV-03 | Convidado abre o link público e consulta o banco | 200 com nome/companions/data; `invite_status=VIEWED` | AC-02 |
| AV-04 | `GET` e `POST` com token inventado e com token vencido (`rsvp_token_expires_at` no passado) | 401 `INVALID_RSVP_TOKEN` nos quatro casos | AC-02 |
| AV-05 | Submeter RSVP e submeter de novo com outros acompanhantes | 200 nas duas; uma linha em `guest_rsvps`; `invite_status=RESPONDED` | AC-03 |
| AV-06 | Submeter com `companionsCount` acima do permitido, com `attending: null` e JSON malformado | 422 `COMPANIONS_EXCEEDED`, 422 `VALIDATION_ERROR` e 400 `MALFORMED_REQUEST`; nada gravado | AC-04 |
| AV-07 | Seis `POST` seguidos com o mesmo IP e token válido | cinco 200 e o sexto 429 `RATE_LIMITED` com `Retry-After` | AC-05 |
| AV-08 | Verificação de módulos | `verify()` passa; `shared` não depende de módulos de negócio | AC-06 |
| AV-09 | `GET` e `POST /api/v1/rsvp/abc` sem `Authorization` | 401 `INVALID_RSVP_TOKEN`, nunca 401 `UNAUTHORIZED` da cadeia | AC-07 |

## Mudança de contrato

Nenhuma. Tabelas, token, status, validade, limites e respostas de erro já estão em `guests.md` §2, §3, §5 e §8; `RsvpPreviewResponse` e `GuestInviteResponse` apenas dão corpo observável a endpoints cuja resposta a spec não detalhava, sem alterar comportamento. A extração do `RateLimiter` para `shared` é mudança de dono de código, não de API, dados ou regra.

## Questões em aberto

- Nenhuma.

## Plano

1. Mover `RateLimiter` e `RateLimitExceededException` para `shared`, adicionar escopo `rsvp` e resolver o IP em utilitário compartilhado.
2. DTOs, exceções e serviço de convite/RSVP com emissão, prévia, upsert e transições de status.
3. Controller público com `@Tag`/`@Operation`/`@ApiResponse` e rate limiting.
4. Testes com as tags da feature; suíte completa no contêiner Maven contra o Compose.
5. `scripts/check-docs.sh`, evidências e entrega.

## Evidências

- Data: 2026-12-11
- Comando: `docker run --rm --network host --user "$(id -u):$(id -g)" -e HOME=/tmp/home -e MAVEN_CONFIG=/tmp/home/.m2 -v ~/.m2:/tmp/home/.m2 -v "$PWD/apps/api":/workspace -w /workspace maven:3.9-eclipse-temurin-21 mvn -B -Duser.home=/tmp/home -DREDIS_PORT=6380 verify`, com `postgres` e `redis` do Compose de pé (Redis publicado em 6380 no host)
- Resultado: Tests run: 209, Failures: 0, Errors: 0, Skipped: 0 (BUILD SUCCESS); Spotless: check limpo
- Commit ou PR verificado: `0747089` (`feat(guests): add token invite and public RSVP with shared rate limiting (feature guests-rsvp)`), branch `main`
- Migrações criadas: nenhuma (as colunas de token e validade já existem em `V8__guests_core.sql`)
- Cenários `manual:` executados (desta feature e os não revogados de delivered/): não há

| Critério | Resultado | Prova |
|---|---|---|
| AC-01 | verde | `RsvpServiceTest` (`guests-rsvp.AC-01`), `RsvpControllerIT` (`guests-rsvp.AC-01`) |
| AC-02 | verde | `RsvpServiceTest` (`guests-rsvp.AC-02`), `RsvpControllerIT` (`guests-rsvp.AC-02`) |
| AC-03 | verde | `RsvpServiceTest` (`guests-rsvp.AC-03`), `RsvpControllerIT` (`guests-rsvp.AC-03`) |
| AC-04 | verde | `RsvpServiceTest` (`guests-rsvp.AC-04`), `RsvpControllerIT` (`guests-rsvp.AC-04`) |
| AC-05 | verde | `RsvpServiceTest` (`guests-rsvp.AC-05`), `RsvpControllerIT` (`guests-rsvp.AC-05`) |
| AC-06 | verde | `ApplicationModulesTest` (`guests-rsvp.AC-06`) |
| AC-07 | verde | `SecurityConfigIT` (`guests-rsvp.AC-07`); revoga `auth-public-routes.AV-01` |
