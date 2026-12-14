# Feature: Importação/exportação CSV e métricas de convidados

> Estado: entregue em 2026-12-11
> Tipo: feature
> Módulos: guests

## Problema e escopo

O casal precisa importar a lista de convidados de uma planilha e acompanhar o total de confirmados na lista. Esta última fatia do módulo `guests` fecha o fluxo: importação CSV tolerante a linhas inválidas, exportação CSV e métricas agregadas, expostas também ao módulo `events` pela API pública.

### Incluído

- `POST /events/{id}/guests/import` com arquivo CSV (multipart, campo `file`) e colunas `name,email,phone,group,companions_allowed,dietary_restrictions`.
- `GET /events/{id}/guests/export` em `text/csv`, com o nome do grupo em cada linha.
- `GET /events/{id}/guests/metrics` com `total`, `confirmed`, `declined`, `pending` e `totalSeats`.
- `GuestPublicApi.getMetrics(UUID)` para o dashboard de `events`, sem criar dependência de `events` em `guests`.

### Fora

- Importação/exportação XLSX e PDF (decisão: XLSX fica para fatia posterior).
- Integração do dashboard de `events` com as métricas (feature própria de `events`; dívida `modulos-ciclo`).
- Rate limiting em import/export (rotas autenticadas).
- Notificação ao casal quando o RSVP muda de status.

## Referências

- Spec: [guests.md](../../specs/guests.md) §1, §3, §4, §5 e §6; [api.md](../../specs/api.md) §5 e §7; [events.md](../../specs/events.md) §5
- ADR: nenhum

## Critérios de aceite

- **AC-01** — `GET /api/v1/events/{eventId}/guests/metrics` por membro responde 200 com `total` (convidados do evento), `confirmed` (RSVPs com `attending=true`), `declined` (`attending=false`), `pending` (sem RSVP) e `totalSeats` (confirmados mais a soma dos acompanhantes dos confirmados).
- **AC-02** — `POST /api/v1/events/{eventId}/guests/import` por membro, com multipart `file` CSV e colunas `name,email,phone,group,companions_allowed,dietary_restrictions`, responde 200 com `imported`, `skipped` e `errors`: linhas válidas viram convidados com `inviteStatus=PENDING`; linhas com nome em branco, e-mail inválido, `companions_allowed` fora de 0..10 ou grupo inexistente são puladas e aparecem em `errors`.
- **AC-03** — `GET /api/v1/events/{eventId}/guests/export` por membro responde 200 com `Content-Type: text/csv`, cabeçalho com as seis colunas e uma linha por convidado do evento, com o grupo pelo nome (vazio quando não há grupo).
- **AC-04** — `GuestPublicApi.getMetrics(UUID eventId)` no pacote raiz de `guests` devolve os mesmos números do endpoint de métricas, sem exigir que `events` conheça tabelas ou serviços do módulo.
- **AC-05** — `ApplicationModules.verify()` passa e `events` continua sem depender de `guests`; as três rotas respondem 401 sem Bearer e 404 `EVENT_NOT_FOUND` para não membro ou evento inexistente.

## Cenários

| ID | Ação | Resultado esperado | AC |
|---|---|---|---|
| AV-01 | Criar convidados com RSVPs confirmados, recusados e sem resposta; consultar métricas | `total`, `confirmed`, `declined`, `pending` e `totalSeats` coerentes | AC-01 |
| AV-02 | Importar CSV com duas linhas válidas e quatro inválidas (nome, e-mail, acompanhantes, grupo) | 200 com `imported=2`, `skipped=4`, `errors` com quatro mensagens; só os válidos no banco | AC-02 |
| AV-03 | Exportar a lista após a importação | 200 `text/csv` com cabeçalho e linhas, grupo por nome | AC-03 |
| AV-04 | Chamar `GuestPublicApi.getMetrics` no mesmo evento | mesmos números do `GET .../metrics` | AC-04 |
| AV-05 | Verificar módulos; chamar as rotas sem token e como não membro | `verify()` passa, `events` não depende de `guests`; 401 e 404 `EVENT_NOT_FOUND` | AC-05 |

## Mudança de contrato

Nenhuma. Tabelas, DTOs, endpoints, colunas de CSV, métricas e `GuestPublicApi` já estão declarados em `guests.md` §1 a §6. `GuestMetricsData` dá corpo ao tipo de retorno da API pública, cujos campos a spec não detalhava, sem alterar comportamento.

## Questões em aberto

- Nenhuma.

## Plano

1. Adicionar `jackson-dataformat-csv` ao `pom.xml`; DTOs `GuestMetricsData` e serviço de métricas.
2. Serviços de importação e exportação CSV com validação linha a linha.
3. Endpoints no `GuestController`, `GuestPublicApi` no pacote raiz e testes com tags.
4. Suíte completa no contêiner Maven contra o Compose.
5. `scripts/check-docs.sh`, evidências e entrega.

## Evidências

- Data: 2026-12-11
- Comando: `docker run --rm --network host --user "$(id -u):$(id -g)" -e HOME=/tmp/home -e MAVEN_CONFIG=/tmp/home/.m2 -v ~/.m2:/tmp/home/.m2 -v "$PWD/apps/api":/workspace -w /workspace maven:3.9-eclipse-temurin-21 mvn -B -Duser.home=/tmp/home -DREDIS_PORT=6380 verify`, com `postgres` e `redis` do Compose de pé (Redis publicado em 6380 no host)
- Resultado: Tests run: 215, Failures: 0, Errors: 0, Skipped: 0 (BUILD SUCCESS); Spotless: check limpo
- Commit ou PR verificado: `275aed8` (`feat(guests): add CSV import/export, metrics and GuestPublicApi (feature guests-io-metrics)`), branch `main`
- Migrações criadas: nenhuma (as colunas de token e validade já existem em `V8__guests_core.sql`)
- Cenários `manual:` executados (desta feature e os não revogados de delivered/): não há

| Critério | Resultado | Prova |
|---|---|---|
| AC-01 | verde | `GuestIOMetricsIT` (`guests-io-metrics.AC-01`) |
| AC-02 | verde | `GuestIOMetricsIT` (`guests-io-metrics.AC-02`) |
| AC-03 | verde | `GuestIOMetricsIT` (`guests-io-metrics.AC-03`) |
| AC-04 | verde | `GuestPublicApiIT` (`guests-io-metrics.AC-04`) |
| AC-05 | verde | `ApplicationModulesTest` (`guests-io-metrics.AC-05`), `GuestIOMetricsIT` (`guests-io-metrics.AC-05`) |
