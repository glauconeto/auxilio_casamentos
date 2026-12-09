# Feature: Criação e gestão do evento

> Estado: entregue em 2026-12-09
> Tipo: feature
> Módulos: events, shared, users

## Problema e escopo

Quem organiza o casamento precisa criar o evento e gerenciá-lo: listar os seus, ver o detalhe, alterar título, descrição e data, e apagá-lo. É a "criação de evento" da Fase 0 do roadmap. É também o que dá efeito real à regra de titularidade da exclusão de conta (ADR-008).

### Incluído

- Migração com a coluna `description` em `events` e a tabela `event_members`.
- `POST /api/v1/events`: o criador vira titular (`owner_id`) e membro `OWNER`; publica `EventCreatedEvent`.
- `GET /api/v1/events` paginado, com os eventos de que a pessoa é membro.
- `GET`, `PATCH` e `DELETE /api/v1/events/{id}`, com autorização por papel; `DELETE` publica `EventDeletedEvent`.
- Infraestrutura de paginação do `shared` (`PageResponse`, `PageMeta`, validação de `page`, `size` e `sort`) e 400 para parâmetro de query com tipo inválido.
- `EventAuthorizationService` e a implementação da porta `EventOwnershipQuery` do `users`.

### Fora

- Membros (`/events/{id}/members`), convites e transferência de titularidade.
- Locais, cronograma, dashboard e cache Redis do dashboard.
- `EventPublicApi`: entra quando o primeiro módulo consumidor precisar dela.
- Consumidores de `EventCreatedEvent` e `EventDeletedEvent` (`budget`, `vendors`).

## Referências

- Spec: [events.md](../../specs/events.md) §2 a §7, §10 e §11; [api.md](../../specs/api.md) §3, §4 e §6; [shared.md](../../specs/shared.md) §2 e §3; [users.md](../../specs/users.md) §4, §5 e §11
- ADR: ADR-008

## Critérios de aceite

- **AC-01** — `POST /api/v1/events` com `title` válido responde 201 com exatamente os campos `id`, `title`, `description`, `weddingDate`, `daysUntilWedding`, `locations` e `createdAt` (ISO-8601 UTC); `title` é gravado sem os espaços das pontas; na mesma transação, a pessoa do token vira `events.owner_id` e membro `OWNER` em `event_members`.
- **AC-02** — `POST /api/v1/events` com `title` ausente, `null`, em branco ou com mais de 255 caracteres depois de aparado, ou com `description` acima de 1000 caracteres, responde 422 `VALIDATION_ERROR` e não cria nada; `weddingDate` fora do formato `AAAA-MM-DD` responde 400 `MALFORMED_REQUEST`.
- **AC-03** — `daysUntilWedding` é o número de dias entre a data de hoje no fuso `app.events.time-zone` (padrão `America/Sao_Paulo`) e `weddingDate`: 0 no dia, negativo depois do casamento e `null` quando não há data; data passada é aceita na criação e na alteração.
- **AC-04** — `locations` é sempre um array vazio nesta entrega.
- **AC-05** — A criação publica `EventCreatedEvent` com `eventId` e `ownerId`.
- **AC-06** — `POST /api/v1/events` com access token válido de conta que não existe mais responde 401 `INVALID_TOKEN` e não cria nada.
- **AC-07** — `GET /api/v1/events` responde 200 com o envelope `{data, meta}` e os seis campos de `meta` (`page`, `size`, `total`, `totalPages`, `hasNext`, `hasPrevious`), listando somente eventos de que a pessoa do token é membro, em qualquer papel; sem parâmetros, `page=0`, `size=20` e ordem por `createdAt` decrescente, com desempate por `id`.
- **AC-08** — `sort` aceita `title`, `weddingDate` e `createdAt`, com direção `asc` ou `desc` (omitida, vale `asc`); eventos sem `weddingDate` ficam no fim nas duas direções.
- **AC-09** — `size` acima de 100 responde 400 `MAX_PAGE_SIZE_EXCEEDED`; `page` negativo, `size` menor que 1, `page` ou `size` não inteiros, e campo ou direção de `sort` fora da lista respondem 400 `MALFORMED_REQUEST`.
- **AC-10** — `GET /api/v1/events/{id}` responde 200 com o evento para membro `OWNER`, `ASSESSOR` ou `COLLABORATOR`; membro `VENDOR` recebe 403 `INSUFFICIENT_ROLE`.
- **AC-11** — `GET`, `PATCH` e `DELETE /api/v1/events/{id}` de evento inexistente, ou de evento de que a pessoa não é membro, respondem 404 `EVENT_NOT_FOUND` com o mesmo corpo nos dois casos; `{id}` que não é UUID responde 400 `MALFORMED_REQUEST`.
- **AC-12** — `PATCH /api/v1/events/{id}` por membro `OWNER` responde 200 com o evento: campo ausente preserva o valor; `title` é aparado e, se `null`, em branco ou acima de 255 caracteres, responde 422; `description: null` remove a descrição e acima de 1000 caracteres responde 422; `weddingDate: null` remove a data; outros campos são ignorados; com 422 nada é alterado; `updated_at` só avança quando algum valor muda.
- **AC-13** — `PATCH` e `DELETE /api/v1/events/{id}` por membro `ASSESSOR`, `COLLABORATOR` ou `VENDOR` respondem 403 `INSUFFICIENT_ROLE` e não alteram nada.
- **AC-14** — `DELETE /api/v1/events/{id}` por membro `OWNER` responde 204 e remove o evento e seus membros; um `GET` depois responde 404 `EVENT_NOT_FOUND`.
- **AC-15** — `EventDeletedEvent` com `eventId` é publicado na transação do `DELETE`, antes da remoção: um listener síncrono ainda encontra a linha do evento.
- **AC-16** — Sem token, as cinco rotas de `/api/v1/events` respondem 401.
- **AC-17** — Com evento criado pela API, `DELETE /api/v1/users/me` do titular responde 409 `ACCOUNT_OWNS_EVENTS`, e a porta `EventOwnershipQuery` implementada pelo `events` responde `true` para titular e `false` para quem não é; depois de o evento ser apagado, a exclusão da conta responde 204.
- **AC-18** — Após as migrações, `events` tem a coluna `description` (`TEXT`, opcional) e existe `event_members` com chaves estrangeiras em cascata para `events` e `users`, unicidade de `(event_id, user_id)` e índices por evento e por usuário; eventos já existentes recebem o titular como membro `OWNER`.
- **AC-19** — `ApplicationModules.verify()` passa; o `events` não é dependência do `users`.

## Cenários

| ID | Ação | Resultado esperado | AC |
|---|---|---|---|
| AV-01 | `POST /events` com `{"title":"  Casamento Ana e Bia  ","description":"Sítio","weddingDate":"<hoje+30>"}` | 201; sete campos; `title` = `Casamento Ana e Bia`; `daysUntilWedding` = 30; `locations` = `[]`; no banco, `owner_id` é a pessoa do token e há uma linha `OWNER` em `event_members` | AC-01, AC-03, AC-04 |
| AV-02 | `POST /events` sem `title`, com `title: null`, `"   "`, 256 caracteres e `description` de 1001 | 422 `VALIDATION_ERROR` em cada caso; nenhum evento novo | AC-02 |
| AV-03 | `POST /events` com `weddingDate: "14/06/2027"` | 400 `MALFORMED_REQUEST` | AC-02 |
| AV-04 | `daysUntilWedding` com relógio fixo em 2027-06-13T23:30:00-03:00 (02:30 UTC de 14/06) e data 2027-06-14 | 1 | AC-03 |
| AV-05 | `daysUntilWedding` para data no próprio dia, para data passada e sem data | 0, negativo e `null` | AC-03 |
| AV-06 | Criar evento com publicação registrada | um `EventCreatedEvent` com o `eventId` criado e o `ownerId` do token | AC-05 |
| AV-07 | `POST /events` com token de conta removida do banco | 401 `INVALID_TOKEN`; nenhum evento com aquele `owner_id` | AC-06 |
| AV-08 | Pessoa A cria três eventos; B cria um; A chama `GET /events` | 200; `data` com os três de A, do mais recente para o mais antigo; `meta` = page 0, size 20, total 3, totalPages 1, hasNext false, hasPrevious false | AC-07 |
| AV-09 | A é inserida como `COLLABORATOR` em evento de B e chama `GET /events` | o evento de B aparece na lista de A | AC-07 |
| AV-10 | `GET /events?size=2&page=1` com três eventos | `data` com um evento; hasNext false, hasPrevious true, totalPages 2 | AC-07 |
| AV-11 | `GET /events?sort=title,asc` e `?sort=weddingDate,desc`, com um evento sem data | ordem alfabética; por data decrescente, com o evento sem data por último | AC-08 |
| AV-12 | `GET /events?size=101` | 400 `MAX_PAGE_SIZE_EXCEEDED` | AC-09 |
| AV-13 | `GET /events` com `page=-1`, `size=0`, `page=abc`, `sort=ownerId,asc` e `sort=title,up` | 400 `MALFORMED_REQUEST` em cada caso | AC-09 |
| AV-14 | `GET /events/{id}` pelo `OWNER` e por membros `ASSESSOR` e `COLLABORATOR` inseridos no banco | 200 com o evento nos três casos | AC-10 |
| AV-15 | `GET /events/{id}` por membro `VENDOR` inserido no banco | 403 `INSUFFICIENT_ROLE` | AC-10 |
| AV-16 | `GET`, `PATCH` e `DELETE` com UUID inexistente e com evento de outra pessoa | 404 `EVENT_NOT_FOUND` em todos, com corpos iguais; o evento alheio segue intacto | AC-11 |
| AV-17 | `GET /events/nao-e-uuid` | 400 `MALFORMED_REQUEST` | AC-11 |
| AV-18 | `PATCH` pelo `OWNER` com `{"title":" Novo "}`, depois `{"description":null,"weddingDate":null}` | 200; `title` = `Novo` e demais preservados; depois descrição e data removidas e `daysUntilWedding` `null` | AC-12 |
| AV-19 | `PATCH` com `title: null`, `title: "  "`, `description` de 1001 e `{"title":"Ok","description":"<1001>"}` | 422 em cada caso; o evento no banco não muda | AC-12 |
| AV-20 | `PATCH` com `{"ownerId":"<outro>","id":"<outro>"}` e depois com os mesmos valores atuais | 200; `owner_id` e `id` intactos; `updated_at` não avança no segundo | AC-12 |
| AV-21 | `PATCH` e `DELETE` por membros `ASSESSOR`, `COLLABORATOR` e `VENDOR` | 403 `INSUFFICIENT_ROLE`; evento intacto | AC-13 |
| AV-22 | `DELETE /events/{id}` pelo `OWNER`, depois `GET` | 204; nenhuma linha em `events` nem em `event_members` para o id; `GET` → 404 `EVENT_NOT_FOUND` | AC-14 |
| AV-23 | `DELETE` com um listener de teste de `EventDeletedEvent` que consulta o evento | o listener recebe o `eventId` e encontra a linha | AC-15 |
| AV-24 | As cinco rotas sem `Authorization` | 401 | AC-16 |
| AV-25 | Titular cria evento pela API e chama `DELETE /users/me` com a senha correta; apaga o evento e repete | 409 `ACCOUNT_OWNS_EVENTS` e conta intacta; depois 204 | AC-17 |
| AV-26 | Bean `EventOwnershipQuery` do contexto, para titular de evento e para pessoa sem evento | `true` e `false` | AC-17 |
| AV-27 | Consulta ao catálogo do Postgres | `description` `text` anulável; `event_members` com FKs `ON DELETE CASCADE`, `UNIQUE (event_id, user_id)` e os dois índices | AC-18 |
| AV-28 | Verificação de módulos | passa; `users` não depende de `events` | AC-19 |

## Mudança de contrato

- Antes: `events.md` não define a ordenação de `GET /events`, o momento da publicação do `EventDeletedEvent`, a semântica de `null` no `PATCH` nem o fuso do `daysUntilWedding` (declarado `int`, sem caso de data ausente); não-membro recebe 403 `UserNotMemberException`; `EventResponse` cita `locations` sem dizer o que vem antes de existir a feature de locais. `api.md` §4 não diz o que acontece com `page` negativo, `size` menor que 1, valor não inteiro ou `sort` desconhecido; parâmetro de query com tipo inválido responde 500; a lista de códigos de `api.md` §6 ainda cita `CANNOT_DELETE_LAST_OWNER`.
- Depois: ordem padrão `createdAt,desc` com desempate por `id`, `sort` limitado a `title`, `weddingDate` e `createdAt`, sem data no fim; `EventDeletedEvent` publicado na transação, antes do `DELETE`; `PATCH` com a mesma semântica de ausente, `null` e valor do `PATCH /users/me` (`title` não aceita `null`); `daysUntilWedding` `Integer`, `null` sem data, calculado no fuso configurado (padrão `America/Sao_Paulo`); não-membro e inexistente respondem 404 `EVENT_NOT_FOUND` e `UserNotMemberException` sai; `VENDOR` não alcança `COLLABORATOR`; `api.md` §4 define 400 `MALFORMED_REQUEST` para os parâmetros inválidos, inclusive tipo inválido em query ou caminho; `api.md` §6 lista `EVENT_NOT_FOUND` e `ACCOUNT_OWNS_EVENTS` no lugar do código antigo.
- Motivo: a primeira feature de `events` precisa dessas regras para ser implementada e testada; o 404 não revela a existência de evento alheio; o fuso evita contagem errada a partir das 21h no Brasil; publicar antes do `DELETE` deixa os consumidores lerem o que a cascata apagaria.

Aprovado pelo responsável pelo projeto em 2026-12-09

## Questões em aberto

- Nenhuma.

## Plano

1. `shared`: `PageResponse`, `PageMeta`, validação de paginação e 400 para tipo inválido.
2. Migração V6 e entidades `Event` e `EventMember`, com repositórios.
3. `EventAuthorizationService`, `EventService`, exceções e `EventController`; porta `EventOwnershipQuery`.
4. Testes `EventServiceTest`, `EventControllerIT` e de módulos, com tags.
5. Suíte completa no contêiner Maven contra o Compose; registro de entrega.

## Evidências

- Data: 2026-12-09
- Comando: `docker run --rm --network host -v apps/api:/workspace -v ~/.m2:/root/.m2 -w /workspace maven:3.9-eclipse-temurin-21 mvn -B test`, com `postgres` e `redis` do Compose de pé (o mesmo `mvn -f apps/api/pom.xml test`, no contêiner Maven)
- Resultado: Tests run: 156, Failures: 0, Errors: 0, Skipped: 0 (BUILD SUCCESS)
- Commit ou PR verificado: `617292875ef6e080d5e471d3f0d6f3af6a3f9d35` (`fix(events): truncate event timestamps to database precision (feature events-core)`), branch `main`, árvore de trabalho limpa
- Filtro por critério: o mesmo comando com `-Dgroups='events-core.AC-01|events-core.AC-02|events-core.AC-03|events-core.AC-04|events-core.AC-05|events-core.AC-06|events-core.AC-07|events-core.AC-08|events-core.AC-09|events-core.AC-10|events-core.AC-11|events-core.AC-12|events-core.AC-13|events-core.AC-14|events-core.AC-15|events-core.AC-16|events-core.AC-17|events-core.AC-18|events-core.AC-19|events-core.AV-01|events-core.AV-02|events-core.AV-03|events-core.AV-04|events-core.AV-05|events-core.AV-06|events-core.AV-07|events-core.AV-08|events-core.AV-09|events-core.AV-10|events-core.AV-11|events-core.AV-12|events-core.AV-13|events-core.AV-14|events-core.AV-15|events-core.AV-16|events-core.AV-17|events-core.AV-18|events-core.AV-19|events-core.AV-20|events-core.AV-21|events-core.AV-22|events-core.AV-23|events-core.AV-24|events-core.AV-25|events-core.AV-26|events-core.AV-27|events-core.AV-28'` no mesmo commit: Tests run: 30, Failures: 0, Errors: 0, Skipped: 0
- Migrações criadas: `V6__events_core.sql` — coluna `events.description`, tabela `event_members` com FKs em cascata, unicidade e índices, e o titular de cada evento existente como `OWNER`; aplicada pelo Flyway na suíte (`flyway_schema_history` com versão 6) e provada sobre um banco em V5 com evento existente (`EventsMigrationIT`)
- Cenários `manual:` executados (desta feature e os não revogados de delivered/): esta feature não tem; `api-docs-exposure.AV-06` executado na stack completa reconstruída no commit verificado: `curl /v3/api-docs` → 200 com `SPRINGDOC_ENABLED=true` no `.env`; 404 `NOT_FOUND` sem a variável (`.env` restaurado)
- Teste de sistema adicional na stack completa reconstruída: `POST /events` → 201 com `daysUntilWedding` 187 para 2027-06-14 e `createdAt` igual ao do `GET` seguinte; `GET /events?sort=weddingDate,desc` → envelope com `meta`; `size=101` → 400 `MAX_PAGE_SIZE_EXCEEDED`; `PATCH {"weddingDate":null}` → data e contagem `null`; `DELETE /users/me` do titular → 409; `DELETE /events/{id}` → 204; `GET` depois → 404 `EVENT_NOT_FOUND`; `DELETE /users/me` → 204

| Critério | Resultado | Prova |
|---|---|---|
| AC-01 | verde | `EventControllerIT` (`events-core.AC-01`) |
| AC-02 | verde | `EventControllerIT` (`events-core.AC-02`) |
| AC-03 | verde | `EventServiceTest` e `EventControllerIT` (`events-core.AC-03`) |
| AC-04 | verde | `EventControllerIT` (`events-core.AC-04`) |
| AC-05 | verde | `EventServiceTest` (`events-core.AC-05`) |
| AC-06 | verde | `EventControllerIT` (`events-core.AC-06`) |
| AC-07 | verde | `EventControllerIT` (`events-core.AC-07`) |
| AC-08 | verde | `EventControllerIT` (`events-core.AC-08`) |
| AC-09 | verde | `EventControllerIT` (`events-core.AC-09`) |
| AC-10 | verde | `EventControllerIT` (`events-core.AC-10`) |
| AC-11 | verde | `EventControllerIT` (`events-core.AC-11`) |
| AC-12 | verde | `EventControllerIT` (`events-core.AC-12`) |
| AC-13 | verde | `EventControllerIT` (`events-core.AC-13`) |
| AC-14 | verde | `EventControllerIT` (`events-core.AC-14`) |
| AC-15 | verde | `EventControllerIT` (`events-core.AC-15`) |
| AC-16 | verde | `EventControllerIT` (`events-core.AC-16`) |
| AC-17 | verde | `EventControllerIT` (`events-core.AC-17`) |
| AC-18 | verde | `EventsMigrationIT` (`events-core.AC-18`) |
| AC-19 | verde | `ApplicationModulesTest` (`events-core.AC-19`) |
