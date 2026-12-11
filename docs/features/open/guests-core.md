# Feature: Núcleo de convidados (CRUD, grupos, listagem e autorização)

> Estado: em andamento
> Tipo: feature
> Módulos: events, guests

## Problema e escopo

O casal precisa montar a lista de convidados do evento e agrupá-la por família/amigos antes de enviar convites. Este é o primeiro corte do módulo `guests`: cria o schema, o domínio, o CRUD de convidados e de grupos, a listagem com filtros e paginação e a autorização por participação no evento. RSVP público, convite, importação/exportação e métricas ficam para fatias seguintes.

### Incluído

- Migração com `guest_groups`, `guests` e `guest_rsvps`, FKs em cascata/`SET NULL`, token único e `invite_status` com default `PENDING`.
- `POST`/`GET /api/v1/events/{eventId}/guests`, `PATCH`/`DELETE /api/v1/guests/{guestId}`.
- Listagem paginada com `page`, `size`, `sort` e os filtros `groupId`, `inviteStatus`, `attending` e `search`.
- CRUD de grupos em `/api/v1/events/{eventId}/guest-groups`; excluir grupo desvincula os convidados.
- Autorização por participação no evento via `EventPublicApi` (`events.md` §9), implementada no módulo `events`.
- DTOs, exceções de domínio, `@Schema`/`@Operation`/`@ApiResponse` e testes com tags.

### Fora

- `POST /guests/{guestId}/invite`, `GET`/`POST /rsvp/{token}` e os status `SENT`/`VIEWED`/`RESPONDED`.
- Importação/exportação CSV/XLSX e `GET /events/{id}/guests/metrics`/`GuestPublicApi`.
- Integração do dashboard de `events` com métricas de convidados (dívida `modulos-ciclo`).
- Rate limiting do RSVP e extração do `RateLimiter` para `shared` (fatia `guests-rsvp`).

## Referências

- Spec: [guests.md](../../specs/guests.md) §1 a §8; [events.md](../../specs/events.md) §5, §6 e §9; [api.md](../../specs/api.md) §3, §4, §5, §6 e §12; [shared.md](../../specs/shared.md) §2 e §3
- ADR: nenhum

## Critérios de aceite

- **AC-01** — A migração cria `guest_groups`, `guests` e `guest_rsvps` com `event_id` e `guest_id` em `ON DELETE CASCADE`, `group_id` em `ON DELETE SET NULL`, `rsvp_token` único, índices de evento/grupo/token/RSVP e `invite_status VARCHAR(30) NOT NULL DEFAULT 'PENDING'`.
- **AC-02** — `POST /api/v1/events/{eventId}/guests` por membro responde 201 com `GuestResponse` (`inviteStatus=PENDING`, `rsvp=null`, `group` preenchido quando informado); `name` em branco, e-mail inválido ou `companionsAllowed` fora de 0..10 respondem 422 `VALIDATION_ERROR` sem gravar.
- **AC-03** — `GET /api/v1/events/{eventId}/guests` por membro responde 200 com o envelope paginado de seis campos em `meta`; `size>100` responde 400 `MAX_PAGE_SIZE_EXCEEDED`, `page<0`, `size<1` e `sort` fora de `name`, `createdAt`, `inviteStatus` respondem 400 `MALFORMED_REQUEST`; a ordem padrão é `name,asc` com desempate por `id`; os filtros `groupId`, `inviteStatus`, `attending` e `search` (nome ou e-mail, sem distinção de maiúsculas) combinam-se entre si.
- **AC-04** — `PATCH /api/v1/guests/{guestId}` por membro atualiza os campos enviados e não nulos (ausente ou `null` preserva o valor atual), respondendo 200 com `GuestResponse`; `name` em branco/acima de 255, e-mail inválido e `companionsAllowed` fora de 0..10 respondem 422 sem alterar nada.
- **AC-05** — `DELETE /api/v1/guests/{guestId}` por membro responde 204 e remove o convidado; sua resposta de RSVP é apagada em cascata.
- **AC-06** — `GET`/`POST /api/v1/events/{eventId}/guest-groups` (array) e `PATCH`/`DELETE /api/v1/events/{eventId}/guest-groups/{groupId}` por membro respondem 200/201/200/204; excluir um grupo mantém os convidados com `group` nulo; grupo inexistente ou de outro evento responde 404 `NOT_FOUND`.
- **AC-07** — Todas as rotas desta feature respondem 401 sem Bearer; para não membro, evento inexistente ou convidado/grupo de outro evento, respondem 404 `EVENT_NOT_FOUND` (convidado/grupo) conforme a regra de não revelar recursos do evento.
- **AC-08** — `EventPublicApi.isMember` e `getWeddingDate` existem no pacote raiz de `events`; `ApplicationModules.verify()` passa, `guests` depende de `events` e `events` não depende de `guests`.

## Cenários

| ID | Ação | Resultado esperado | AC |
|---|---|---|---|
| AV-01 | Aplicar a migração e consultar o catálogo | as três tabelas, colunas, FKs, índices e o default `PENDING` existem | AC-01 |
| AV-02 | Criar convidado com grupo e `companionsAllowed=2` como membro | 201 com `GuestResponse` completo, `inviteStatus=PENDING` e `rsvp=null` | AC-02 |
| AV-03 | Criar convidado com `name` em branco e com e-mail inválido | 422 `VALIDATION_ERROR` com `details`, nenhuma linha gravada | AC-02 |
| AV-04 | Listar com `page=1&size=2&sort=name,desc` | 200 com dois itens e `meta` coerente na ordem pedida | AC-03 |
| AV-05 | Listar com `size=101`, `page=-1` e `sort=email,asc` | 400 `MAX_PAGE_SIZE_EXCEEDED` no primeiro; 400 `MALFORMED_REQUEST` nos outros | AC-03 |
| AV-06 | Listar com `groupId`, `inviteStatus`, `attending=true` e `search=ana` | só os convidados que satisfazem todos os filtros | AC-03 |
| AV-07 | `PATCH` com `notes` novo, com `email: null` e com `name: ""` | 200 com `notes` alterado e `email` preservado; 422 sem alterar nada no último | AC-04 |
| AV-08 | `DELETE` de convidado com RSVP gravado e de convidado de outro evento | 204 com convidado e RSVP removidos; 404 para o outro evento | AC-05, AC-07 |
| AV-09 | Criar grupo, listar, renomear e excluir com convidado vinculado | 201/200/200/204; o convidado permanece com `group` nulo | AC-06 |
| AV-10 | `PATCH` e `DELETE` de grupo de outro evento e inexistente | 404 `NOT_FOUND` nos casos, sem alterar nada | AC-06 |
| AV-11 | Chamar as rotas sem token e como não membro | 401 sem token; 404 `EVENT_NOT_FOUND` como não membro | AC-07 |
| AV-12 | Verificar módulos e consultar `EventPublicApi` | `verify()` passa; `isMember` e `getWeddingDate` refletem membros e data; `events` não depende de `guests` | AC-08 |

## Mudança de contrato

Nenhuma. `EventPublicApi` já está declarado em `events.md` §9 e as rotas/tabelas em `guests.md`; a semântica de `PATCH` (ausente ou `null` preserva) segue a convenção de atualização parcial e não altera o contrato publicado.

## Questões em aberto

- Nenhuma.

## Plano

1. `EventPublicApi` e sua implementação em `events`; migração `V8__guests_core.sql`.
2. Entidades, repositórios, DTOs e exceções de `guests`.
3. Serviços, autorização por membro e controllers com documentação OpenAPI.
4. Testes com as tags da feature; suíte completa no contêiner Maven contra o Compose.
5. `scripts/check-docs.sh` e evidências.

## Retomada

- Branch: main (sem commits novos; HEAD em `4b06107`)
- Último commit: 4b06107 (docs(status): align known debts with existing tests and schemas)
- AC verdes (comando e resultado): `docker run --rm --network host --user "$(id -u):$(id -g)" -e HOME=/tmp/home -e MAVEN_CONFIG=/tmp/home/.m2 -v ~/.m2:/tmp/home/.m2 -v "$PWD/apps/api":/workspace -w /workspace maven:3.9-eclipse-temurin-21 mvn -B -Duser.home=/tmp/home -DREDIS_PORT=6380 verify` → Tests run: 194, Failures: 0, Errors: 0; `scripts/check-docs.sh` → 0 falhas, 1 aviso (arquivo `ApplicationModulesTest.java` alterado com tags de registros entregues, sem mudança de asserção)
- Arquivos não commitados: `docs/status.md`, `docs/features/open/guests-core.md`, `apps/api/src/main/resources/db/migration/V8__guests_core.sql`, `apps/api/src/main/java/com/auxiliocasamento/events/EventPublicApi.java`, `apps/api/src/main/java/com/auxiliocasamento/events/application/EventPublicApiImpl.java`, todo `apps/api/src/main/java/com/auxiliocasamento/guests/`, `apps/api/src/test/java/com/auxiliocasamento/ApplicationModulesTest.java`, `apps/api/src/test/java/com/auxiliocasamento/events/api/EventPublicApiIT.java`, todo `apps/api/src/test/java/com/auxiliocasamento/guests/`
- Próxima ação: com autorização, commitar a fatia e movê-la para `delivered/`; em seguida abrir `guests-rsvp`
- Bloqueio: autorização para commitar não dada

## Evidências

- Data: 2026-12-11
- Comando: `docker run --rm --network host --user "$(id -u):$(id -g)" -e HOME=/tmp/home -e MAVEN_CONFIG=/tmp/home/.m2 -v ~/.m2:/tmp/home/.m2 -v "$PWD/apps/api":/workspace -w /workspace maven:3.9-eclipse-temurin-21 mvn -B -Duser.home=/tmp/home -DREDIS_PORT=6380 verify`, com `postgres` e `redis` do Compose de pé (Redis publicado em 6380 no host)
- Resultado: Tests run: 194, Failures: 0, Errors: 0, Skipped: 0 (BUILD SUCCESS); Spotless: check limpo
- Commit ou PR verificado: nenhum — aguardando autorização para commitar
- Migrações criadas: `V8__guests_core.sql` — `guest_groups`, `guests` e `guest_rsvps`, FKs em cascata/`SET NULL`, `rsvp_token` único, índices e `invite_status` default `PENDING`
- Cenários `manual:` executados (desta feature e os não revogados de delivered/): não há

| Critério | Resultado | Prova |
|---|---|---|
| AC-01 | verde | `GuestsMigrationIT` (`guests-core.AC-01`) |
| AC-02 | verde | `GuestControllerIT` (`guests-core.AC-02`), `GuestServiceTest` (`guests-core.AC-02`) |
| AC-03 | verde | `GuestControllerIT` (`guests-core.AC-03`), `GuestServiceTest` (`guests-core.AC-03`) |
| AC-04 | verde | `GuestControllerIT` (`guests-core.AC-04`), `GuestServiceTest` (`guests-core.AC-04`) |
| AC-05 | verde | `GuestControllerIT` (`guests-core.AC-05`), `GuestServiceTest` (`guests-core.AC-05`) |
| AC-06 | verde | `GuestGroupControllerIT` (`guests-core.AC-06`) |
| AC-07 | verde | `GuestControllerIT` (`guests-core.AC-07`), `GuestServiceTest` (`guests-core.AC-07`) |
| AC-08 | verde | `EventPublicApiIT` (`guests-core.AC-08`), `ApplicationModulesTest` (`guests-core.AC-08`) |
