# Feature: rotas públicas por método e caminho exatos

> Estado: entregue em 2026-12-03
> Tipo: feature
> Módulos: auth

## Problema e escopo

A cadeia de segurança libera qualquer método sob `/rsvp/**` e `/api/v1/registry/public/**`, além de `POST /api/v1/registry/*/reserve`, rota que nenhuma spec de módulo define. Já o RSVP previsto em `/api/v1/rsvp/{token}` exige Bearer. O resultado esperado é que só os métodos e caminhos públicos das specs sejam anônimos, para que nenhum endpoint futuro nasça público por engano.

### Incluído

- Regras anônimas exatas para o RSVP e a lista pública de presentes sob `/api/v1`.
- Remoção das regras `/rsvp/**` e `/api/v1/registry/*/reserve`.

### Fora

- Controllers de RSVP e de presentes, validação dos tokens de URL e rate limiting dessas rotas (features dos módulos `guests` e `registry`).
- Página web de RSVP.
- Rotas da documentação OpenAPI (feature `api-docs-exposure`).

## Referências

- Specs: [auth.md](../../specs/auth.md) §7; [guests.md](../../specs/guests.md) §4; [registry.md](../../specs/registry.md) §4; [api.md](../../specs/api.md) §2
- ADR: [ADR-005](../../adr/ADR-005-auth-proprio.md)

## Critérios de aceite

"Anônimo" significa que a cadeia de segurança não exige token: a requisição nunca recebe 401 `UNAUTHORIZED` dela. Sem controller no caminho, a resposta é 404 `NOT_FOUND`.

- **AC-01** — `GET` e `POST /api/v1/rsvp/{token}` são anônimos: sem header `Authorization`, a cadeia de segurança não responde 401 `UNAUTHORIZED`.
- **AC-02** — `GET /api/v1/registry/public/{token}`, `POST` e `DELETE /api/v1/registry/public/{token}/items/{itemId}/reserve` são anônimos: sem header `Authorization`, a cadeia de segurança não responde 401 `UNAUTHORIZED`.
- **AC-03** — Sem token, qualquer outro método nesses caminhos responde 401 `UNAUTHORIZED`: `PUT`, `PATCH` e `DELETE` em `/api/v1/rsvp/{token}`; `POST`, `PUT`, `PATCH` e `DELETE` em `/api/v1/registry/public/{token}`; `GET`, `PUT` e `PATCH` em `/api/v1/registry/public/{token}/items/{itemId}/reserve`.
- **AC-04** — Sem token, outros caminhos sob esses prefixos respondem 401 `UNAUTHORIZED`: `/api/v1/rsvp`, `/api/v1/rsvp/{token}/extra`, `/api/v1/registry/public`, `/api/v1/registry/public/{token}/items` e `/api/v1/registry/public/{token}/items/{itemId}`.
- **AC-05** — `GET` e `POST /rsvp/{token}`, fora de `/api/v1`, deixam de ser anônimos na API: sem token respondem 401 `UNAUTHORIZED`.
- **AC-06** — `POST /api/v1/registry/{id}/reserve` deixa de ser anônimo: sem token responde 401 `UNAUTHORIZED`.
- **AC-07** — As demais rotas anônimas continuam: `POST /api/v1/auth/register`, `/login` e `/refresh` chegam à validação do corpo sem token, e `GET /actuator/health` responde 200.

## Cenários

Todas as requisições sem header `Authorization`.

| ID | Ação | Resultado esperado | AC |
|---|---|---|---|
| AV-01 | `GET` e `POST /api/v1/rsvp/abc` | 404 `NOT_FOUND` enquanto não houver controller; nunca 401 `UNAUTHORIZED` | AC-01 |
| AV-02 | `GET /api/v1/registry/public/abc`; `POST` e `DELETE /api/v1/registry/public/abc/items/1/reserve` | 404 `NOT_FOUND` enquanto não houver controller; nunca 401 `UNAUTHORIZED` | AC-02 |
| AV-03 | Cada método não listado de AC-03 nos três caminhos | 401 `UNAUTHORIZED` | AC-03 |
| AV-04 | `GET` e `POST` em cada caminho de AC-04 | 401 `UNAUTHORIZED` | AC-04 |
| AV-05 | `GET` e `POST /rsvp/abc` | 401 `UNAUTHORIZED` | AC-05 |
| AV-06 | `POST /api/v1/registry/abc/reserve` | 401 `UNAUTHORIZED` | AC-06 |
| AV-07 | `POST` com corpo `{}` em register, login e refresh; `GET /actuator/health` | 422 `VALIDATION_ERROR` nos três; 200 no health | AC-07 |

## Mudança de contrato

- Antes: `auth.md` §7 listava como públicos `GET /rsvp/**`, `GET /api/v1/registry/public/**` e `/api/v1/registry/*/reserve`.
- Depois: cinco rotas sob `/api/v1`, por método e caminho exatos; todo o resto exige Bearer.
- Motivo: alinhar a segurança às rotas de `guests.md` e `registry.md` e reduzir a superfície anônima.

Aprovado pelo responsável pelo projeto em 2026-12-03

## Questões em aberto

- Nenhuma.

## Plano

1. Em `SecurityConfig`, substituir as regras de RSVP e de presentes pelas cinco combinações de método e caminho.
2. Ajustar os testes existentes de `SecurityConfigIT` que fixam as rotas antigas: o de rotas públicas espera 404 em `GET /rsvp/qualquer-link` e o de reserva espera `POST /api/v1/registry/qualquer/reserve` anônimo; os dois passam a esperar 401.
3. Acrescentar os cenários em `SecurityConfigIT` e aplicar as tags.
4. Executar a suíte completa.

## Evidências

- Data: 2026-12-03
- Ambiente: `postgres`, `redis` e `rabbitmq` do Compose de pé; suíte executada dentro de um contêiner `maven:3.9-eclipse-temurin-21` (Maven 3.9.16, Java 21.0.12.1) com `--network host`, cache `~/.m2` montado
- Comando: `docker run --rm --network host -v apps/api:/workspace -v ~/.m2:/root/.m2 -w /workspace maven:3.9-eclipse-temurin-21 mvn -B test`
- Resultado: Tests run: 115, Failures: 0, Errors: 0, Skipped: 0 (BUILD SUCCESS)
- Commit ou PR verificado: `fd0bf3f36a0aa6f5baa32a0e386e2a3232fd538a` (`feat(auth): public routes by exact method and path (feature auth-public-routes)`), branch `main`, árvore de trabalho limpa após o commit
- Filtro por critério: `docker run --rm --network host -v apps/api:/workspace -v ~/.m2:/root/.m2 -w /workspace maven:3.9-eclipse-temurin-21 mvn -B test -Dgroups='auth-public-routes.AC-01|auth-public-routes.AC-02|auth-public-routes.AC-03|auth-public-routes.AC-04|auth-public-routes.AC-05|auth-public-routes.AC-06|auth-public-routes.AC-07|auth-public-routes.AV-01|auth-public-routes.AV-02|auth-public-routes.AV-03|auth-public-routes.AV-04|auth-public-routes.AV-05|auth-public-routes.AV-06|auth-public-routes.AV-07'` no mesmo commit: Tests run: 7, Failures: 0, Errors: 0, Skipped: 0
- Migrações criadas: nenhuma
- Cenários `manual:` executados (desta feature e os não revogados de delivered/): não há (nenhum registro entregue declara `manual:`)

"Aprovado" abaixo significa que todos os testes com a tag do critério passaram na execução da suíte completa.

| Critério | Resultado | Prova |
|---|---|---|
| AC-01 | Aprovado | `auth-public-routes.AC-01`, 1 teste (`SecurityConfigIT`) |
| AC-02 | Aprovado | `auth-public-routes.AC-02`, 1 teste (`SecurityConfigIT`) |
| AC-03 | Aprovado | `auth-public-routes.AC-03`, 1 teste (`SecurityConfigIT`) |
| AC-04 | Aprovado | `auth-public-routes.AC-04`, 1 teste (`SecurityConfigIT`) |
| AC-05 | Aprovado | `auth-public-routes.AC-05`, 1 teste (`SecurityConfigIT`) |
| AC-06 | Aprovado | `auth-public-routes.AC-06`, 1 teste (`SecurityConfigIT`) |
| AC-07 | Aprovado | `auth-public-routes.AC-07`, 1 teste (`SecurityConfigIT`) |
