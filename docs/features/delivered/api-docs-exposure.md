# Feature: documentação OpenAPI pública só quando habilitada

> Estado: entregue em 2026-12-03
> Tipo: feature
> Módulos: auth, infra

## Problema e escopo

A documentação anuncia o Swagger UI e `/v3/api-docs`, mas as quatro rotas exigem Bearer, que o navegador não envia ao abri-las. Ao mesmo tempo, qualquer conta recém-registrada consegue ler a spec. O resultado esperado é a documentação aberta no navegador em desenvolvimento e inexistente onde não for habilitada.

### Incluído

- Variável de ambiente `SPRINGDOC_ENABLED`, com padrão `false`.
- Acesso anônimo à documentação quando habilitada e 404 quando desabilitada.
- Variável ligada no ambiente de desenvolvimento do Compose.

### Fora

- Declarar o esquema Bearer no OpenAPI para testar rotas protegidas pela UI.
- Ambiente e implantação de produção.
- Completar anotações `@Schema` e `@Operation` dos endpoints existentes.

## Referências

- Specs: [api.md](../../specs/api.md) §12; [auth.md](../../specs/auth.md) §7
- ADR: Nenhum
- Convenções: [AGENTS.md](../../../AGENTS.md) §6

## Critérios de aceite

- **AC-01** — Sem `SPRINGDOC_ENABLED` definida (padrão `false`) ou com `false`, `GET` em `/swagger-ui.html`, `/swagger-ui/index.html`, `/v3/api-docs` e `/v3/api-docs/swagger-config` responde 404 `NOT_FOUND` no envelope padrão, tanto sem token quanto com access token válido.
- **AC-02** — Com `SPRINGDOC_ENABLED=true`, sem token, `GET /v3/api-docs` responde 200 com o documento OpenAPI em JSON (campo `openapi` presente e `paths` contendo `/api/v1/auth/login`) e `GET /v3/api-docs/swagger-config` responde 200.
- **AC-03** — Com `SPRINGDOC_ENABLED=true`, sem token, `GET /swagger-ui.html` responde 302 para `/swagger-ui/index.html` e `GET /swagger-ui/index.html` responde 200 com HTML.
- **AC-04** — Habilitar a documentação não muda o acesso às demais rotas: uma rota protegida sem token continua respondendo 401 `UNAUTHORIZED` e `GET /actuator/health` continua anônimo, com 200.
- **AC-05** — No ambiente do Compose, `.env.example` traz `SPRINGDOC_ENABLED=true` e o serviço `api` repassa a variável: com ela no `.env`, `GET /v3/api-docs` anônimo responde 200; sem ela no `.env`, 404. manual: subir a stack completa nas duas configurações e consultar com `curl`; o repasse de variável pelo Compose não é alcançado pela suíte JUnit.

## Cenários

| ID | Ação | Resultado esperado | AC |
|---|---|---|---|
| AV-01 | Aplicação sem a variável: `GET` anônimo nos quatro caminhos | 404 `NOT_FOUND` em todos | AC-01 |
| AV-02 | Aplicação com a variável `false`: `GET` nos quatro caminhos com access token válido | 404 `NOT_FOUND` em todos | AC-01 |
| AV-03 | Aplicação com a variável `true`: `GET` anônimo em `/v3/api-docs` e `/v3/api-docs/swagger-config` | 200; o documento tem `openapi` e o caminho `/api/v1/auth/login` | AC-02 |
| AV-04 | Aplicação com a variável `true`: `GET` anônimo em `/swagger-ui.html` e depois em `/swagger-ui/index.html` | 302 para `/swagger-ui/index.html`; em seguida 200 com HTML | AC-03 |
| AV-05 | Aplicação com a variável `true`: `GET` anônimo em uma rota protegida e em `/actuator/health` | 401 `UNAUTHORIZED` na primeira; 200 no health | AC-04 |
| AV-06 | manual: criar o `.env` a partir do `.env.example`, subir a stack completa e consultar `/v3/api-docs` com `curl`; remover a variável do `.env`, recriar o serviço `api` e consultar de novo (o repasse pelo Compose não é testável pela suíte) | 200 na primeira consulta; 404 na segunda | AC-05 |

## Mudança de contrato

- Antes: `api.md` anunciava a spec e a UI sem condição, e `auth.md` §7 não as listava como públicas.
- Depois: servidas e anônimas somente com `SPRINGDOC_ENABLED=true`; padrão `false`; desabilitadas respondem 404.
- Motivo: a UI protegida não abre no navegador, e em produção o mapa da API não deve ficar exposto.

Aprovado pelo responsável pelo projeto em 2026-12-03

## Questões em aberto

Não impedem implementar nem testar, e nenhum critério as fixa:

- A variante `/v3/api-docs.yaml` deve seguir a mesma regra? O contrato não a cita; hoje exige Bearer como qualquer rota não listada.

## Plano

1. Em `application.yml`, ligar `springdoc.api-docs.enabled` e `springdoc.swagger-ui.enabled` a `SPRINGDOC_ENABLED`, com padrão `false`.
2. Em `SecurityConfig`, liberar os quatro padrões de caminho. A liberação vale também com a documentação desabilitada, para que a resposta seja 404 e não 401.
3. Em `infra/compose`, acrescentar a variável ao `.env.example` (`true`) e ao serviço `api` do `docker-compose.yml` (padrão `false`); documentar no README do Compose. Quem roda `mvn spring-boot:run` ou já tem um `.env` precisa definir a variável.
4. Criar os testes de integração com a documentação desabilitada e habilitada, em contextos separados, e aplicar as tags. O caso do padrão não pode herdar `SPRINGDOC_ENABLED` do ambiente de quem roda a suíte. Nenhum teste existente fixa essas rotas.
5. Executar a suíte completa e o cenário manual.

## Evidências

- Data: 2026-12-03
- Ambiente: `postgres`, `redis` e `rabbitmq` do Compose de pé; suíte executada dentro de um contêiner `maven:3.9-eclipse-temurin-21` (Maven 3.9.16, Java 21.0.12.1) com `--network host`, cache `~/.m2` montado
- Comando: `docker run --rm --network host -v apps/api:/workspace -v ~/.m2:/root/.m2 -w /workspace maven:3.9-eclipse-temurin-21 mvn -B test`
- Resultado: Tests run: 110, Failures: 0, Errors: 0, Skipped: 0 (BUILD SUCCESS)
- Commit ou PR verificado: `4103ffca926f9cb382d538ee58bff07cf3e069c9` (`feat(auth): expose OpenAPI docs only when enabled (feature api-docs-exposure)`), branch `main`, árvore de trabalho limpa após o commit
- Filtro por critério: `docker run --rm --network host -v apps/api:/workspace -v ~/.m2:/root/.m2 -w /workspace maven:3.9-eclipse-temurin-21 mvn -B test -Dgroups='api-docs-exposure.AC-01|api-docs-exposure.AC-02|api-docs-exposure.AC-03|api-docs-exposure.AC-04|api-docs-exposure.AC-05|api-docs-exposure.AV-01|api-docs-exposure.AV-02|api-docs-exposure.AV-03|api-docs-exposure.AV-04|api-docs-exposure.AV-05|api-docs-exposure.AV-06'` no mesmo commit: Tests run: 5, Failures: 0, Errors: 0, Skipped: 0
- Migrações criadas: nenhuma
- Cenário `manual:` AV-06 executado na mesma data, contra a stack completa do Compose (`docker compose -f infra/compose/docker-compose.yml up -d --build api`, serviço `healthy` em ambas as configurações):
  - com `SPRINGDOC_ENABLED=true` no `infra/compose/.env`: `curl -s -o /dev/null -w "%{http_code}" http://127.0.0.1:8080/v3/api-docs` → `200`, corpo com `{"openapi":"3.0.1",...}`
  - sem a variável no `.env` (conteúdo original restaurado): a mesma consulta → `404` com corpo `{"error":{"code":"NOT_FOUND","message":"Recurso não encontrado","details":null}}`

"Aprovado" abaixo significa que todos os testes com a tag do critério passaram na execução da suíte completa (AC-05, pelo cenário `manual:` executado e registrado acima).

| Critério | Resultado | Prova |
|---|---|---|
| AC-01 | Aprovado | `api-docs-exposure.AC-01`, 2 testes (`SpringdocDisabledIT`) |
| AC-02 | Aprovado | `api-docs-exposure.AC-02`, 1 teste (`SpringdocEnabledIT`) |
| AC-03 | Aprovado | `api-docs-exposure.AC-03`, 1 teste (`SpringdocEnabledIT`) |
| AC-04 | Aprovado | `api-docs-exposure.AC-04`, 1 teste (`SpringdocEnabledIT`) |
| AC-05 | Aprovado | cenário `manual:` AV-06 executado (Compose + `curl`, 200 com a variável e 404 sem) |
