# Feature: Respostas definidas para entradas que davam erro 500

> Estado: entregue em 2026-12-14
> Tipo: correção
> Módulos: shared, auth, guests, budget, events

## Problema e escopo

Entradas comuns de um cliente respondiam 500 `INTERNAL_ERROR`, ou um erro de outro assunto, porque só eram barradas pelo banco ou por exceções do framework sem mapeamento: arquivo de importação sem a parte `file` ou acima do limite, `Content-Type` errado, texto com o caractere nulo, linha de CSV maior que a coluna, grupo de nome repetido na importação, valor monetário maior que a coluna e convite aceito com o token de uma conta já excluída.

### Incluído

- Mapeamento de parte ausente (400), upload acima do limite (413) e `Content-Type` não suportado (415).
- Recusa do caractere nulo em corpo JSON e em parâmetros (400).
- Importação CSV: limites por linha e escolha do grupo quando há nomes repetidos.
- Limite de dígitos de `amount` e `plannedAmount` (422).
- Aceite de convite com access token de conta inexistente (401).

### Fora

- `Accept` que a rota não produz (406), inclusive o erro da exportação CSV pedido com `Accept: text/csv`.
- Unicidade de nome de grupo: nomes repetidos seguem permitidos.
- CSV com BOM ou com `;` como separador.
- Corrida entre excluir categoria e criar despesa nela.
- Limite de tamanho de `notes` e `dietaryRestrictions` no `PATCH` de convidado.
- Caractere nulo no caminho da URL: o servidor HTTP já recusa a requisição com 400 antes da aplicação, com a página de erro dele.

## Referências

- Spec: [shared.md](../../specs/shared.md) §2; [api.md](../../specs/api.md) §5, §6 e §7; [guests.md](../../specs/guests.md) §5; [budget.md](../../specs/budget.md) §3 e §5; [events.md](../../specs/events.md) §4
- ADR: Nenhum

## Critérios de aceite

- **AC-01** — `POST /api/v1/events/{eventId}/guests/import` em `multipart/form-data` sem a parte `file` responde 400 `MALFORMED_REQUEST` no envelope de erro.
- **AC-02** — `POST /api/v1/events/{eventId}/guests/import` com um arquivo acima de 1 MB responde 413 `PAYLOAD_TOO_LARGE` no envelope de erro.
- **AC-03** — `Content-Type` que a rota não aceita responde 415 `UNSUPPORTED_MEDIA_TYPE`: `POST /api/v1/events` com `text/plain` e `POST /api/v1/events/{eventId}/guests/import` com `application/json`.
- **AC-04** — Corpo JSON com o caractere nulo (U+0000) em um campo de texto responde 400 `MALFORMED_REQUEST` e nada é gravado: em `POST /api/v1/events` (no título) a resposta não é 401 `INVALID_TOKEN`, e em `POST /api/v1/auth/register` (no nome) não é 409 `EMAIL_ALREADY_IN_USE` nem a conta é criada.
- **AC-05** — Parâmetro de query com o caractere nulo responde 400 `MALFORMED_REQUEST`: `search` em `GET /api/v1/events/{eventId}/guests`.
- **AC-06** — Na importação CSV, a linha com nome acima de 255 caracteres, e-mail acima de 255, telefone acima de 30, restrições alimentares acima de 500 ou com o caractere nulo é pulada e aparece em `errors`; as demais linhas do arquivo são importadas e a resposta é 200.
- **AC-07** — Na importação CSV, o grupo é procurado pelo nome sem diferenciar maiúsculas: com um único grupo que casa, a linha entra nele; com dois grupos que só diferem em maiúsculas, entra no de grafia idêntica; se a grafia não coincide com nenhum dos dois, ou se há dois grupos de nome idêntico, a linha é pulada com `grupo ambíguo` em `errors`. Em todos os casos a resposta é 200.
- **AC-08** — `amount` de despesa e `plannedAmount` de categoria com mais de 10 dígitos inteiros ou mais de 2 casas decimais respondem 422 `VALIDATION_ERROR` apontando o campo, na criação e na atualização, sem gravar nem alterar nada; `9999999999.99` é aceito.
- **AC-09** — `POST /api/v1/invites/{token}/accept` com access token válido de uma conta que não existe responde 401 `INVALID_TOKEN`; o evento continua com os mesmos membros e o convite continua valendo.

## Cenários

| ID | Ação | Resultado esperado | AC |
|---|---|---|---|
| AV-01 | Importar com `multipart/form-data` que só traz outra parte | 400 `MALFORMED_REQUEST` | AC-01 |
| AV-02 | Enviar por HTTP real um CSV de cerca de 1,2 MB | 413 `PAYLOAD_TOO_LARGE` | AC-02 |
| AV-03 | `POST /events` com `text/plain`; importação com `application/json` | 415 `UNSUPPORTED_MEDIA_TYPE` nos dois | AC-03 |
| AV-04 | `POST /events` com U+0000 no título | 400 `MALFORMED_REQUEST` | AC-04 |
| AV-05 | `POST /auth/register` com U+0000 no nome | 400 `MALFORMED_REQUEST`; nenhuma conta com o e-mail | AC-04 |
| AV-06 | Listar convidados com U+0000 em `search` | 400 `MALFORMED_REQUEST` | AC-05 |
| AV-07 | Importar CSV com uma linha válida e uma linha para cada limite estourado e para o caractere nulo | 200; uma importada, cinco puladas, cada uma em `errors` com o número da linha | AC-06 |
| AV-08 | Importar citando `Familia`, `familia` e `FAMILIA` com os grupos `Familia` e `familia` | As duas primeiras entram no grupo de grafia idêntica; a terceira é pulada com `grupo ambíguo` | AC-07 |
| AV-09 | Importar citando `amigos` com o único grupo `Amigos`, e `Padrinhos` com dois grupos `Padrinhos` | A primeira entra em `Amigos`; a segunda é pulada com `grupo ambíguo` | AC-07 |
| AV-10 | Criar e atualizar despesa com `amount` de 11 dígitos inteiros e de 3 casas decimais | 422 no campo `amount`; nenhuma despesa criada e a existente inalterada | AC-08 |
| AV-11 | Criar e atualizar categoria com `plannedAmount` de 11 dígitos inteiros e de 3 casas decimais | 422 no campo `plannedAmount`; nenhuma categoria criada e a existente inalterada | AC-08 |
| AV-12 | Criar despesa com `amount` `9999999999.99` | 201 | AC-08 |
| AV-13 | Aceitar convite com access token de conta inexistente; depois consultar membros e a prévia do convite | 401 `INVALID_TOKEN`; um só membro; prévia 200 | AC-09 |

## Mudança de contrato

- Antes: `shared.md` §2 não mapeava parte ausente, upload acima do limite nem `Content-Type` não suportado, e `api.md` não tinha os status 413 e 415; nenhuma spec tratava o caractere nulo; `guests.md` §5 não dizia que limites valem por linha do CSV nem como achar o grupo quando há nomes repetidos; `budget.md` não limitava os dígitos de `amount` e `plannedAmount`; `events.md` §4 só previa 401 `INVALID_TOKEN` de conta inexistente em `POST /events`.
- Depois: parte ou parâmetro obrigatório ausente responde 400 `MALFORMED_REQUEST`; upload acima do limite, 413 `PAYLOAD_TOO_LARGE`; `Content-Type` não suportado, 415 `UNSUPPORTED_MEDIA_TYPE`; texto com o caractere nulo, 400 `MALFORMED_REQUEST`; a linha do CSV segue os limites do `CreateGuestRequest` e a regra de escolha do grupo; valores monetários do orçamento têm no máximo 10 dígitos inteiros e 2 casas decimais (422, sem arredondar); o aceite de convite com token de conta inexistente responde 401 `INVALID_TOKEN`.
- Motivo: essas entradas respondiam 500, ou um erro de outro assunto, e a importação inteira era perdida por causa de uma linha.

Aprovado pelo responsável pelo projeto em 2026-12-14

## Questões em aberto

- Nenhuma.

## Plano

1. Commitar as specs (`docs(spec): ... (feature input-error-responses)`).
2. `shared`: mapear as três exceções do framework e recusar o caractere nulo.
3. `guests`: validar limites por linha e resolver o grupo na importação.
4. `budget`: limitar os dígitos dos valores monetários.
5. `events`: recusar o aceite de convite de conta inexistente.
6. Rodar a suíte completa e conferir na stack completa; entregar.

## Evidências

- Data: 2026-12-14
- Comando: `docker run --rm --network host --user "$(id -u):$(id -g)" -e HOME=/tmp/home -e MAVEN_CONFIG=/tmp/home/.m2 -e DB_NAME=auxilio_input_errors -v ~/.m2:/tmp/home/.m2 -v "$PWD/apps/api":/workspace -w /workspace maven:3.9-eclipse-temurin-21 mvn -B -Duser.home=/tmp/home verify` (suíte completa e formatação, em contêiner), com `postgres` e `redis` do Compose de pé
- Resultado: Tests run: 289, Failures: 0, Errors: 0, Skipped: 0; BUILD SUCCESS
- Commit ou PR verificado: `0c3c17d`
- Migrações criadas: nenhuma
- Cenários `manual:` executados (desta feature e os não revogados de delivered/): esta feature não tem. `api-docs-exposure.AV-06` na stack completa reconstruída no commit verificado (serviço `api` do Compose, porta 18080, `.env` gerado do `.env.example` com segredo novo): `/v3/api-docs` → 200 com `SPRINGDOC_ENABLED=true` e 404 sem a variável. `jwt-secret-required.AV-06`: erro do Compose citando `JWT_SECRET`. `ci-lint.AV-07` só na parte local (`shellcheck` em contêiner, saída 0) e `ci-lint.AV-08` só na construção local da imagem. Não executados antes da entrega: `ci-lint.AV-01` a `AV-05`, que dependem do GitHub Actions, e `AV-06`, coberto aqui apenas pela checagem de formatação do `verify`.
- Conferência adicional na stack completa, com `curl`: importação sem a parte `file` → 400 `MALFORMED_REQUEST`; arquivo de 1,3 MB → 413 `PAYLOAD_TOO_LARGE`; `Content-Type: text/plain` em `POST /events` e `application/json` na importação → 415 `UNSUPPORTED_MEDIA_TYPE`; caractere nulo em título de evento, título de tarefa, nome do perfil, nome do registro e `search` → 400 `MALFORMED_REQUEST`; CSV com telefone e nome acima do limite e grupo ambíguo → 200, com as linhas em `errors` e as demais importadas; `amount` e `plannedAmount` fora do limite → 422 `VALIDATION_ERROR` no campo; aceite de convite com o token de uma conta recém-excluída → 401 `INVALID_TOKEN`, com a prévia do convite ainda em 200. Nenhum `Erro não tratado` no log do contêiner.
- A mesma conferência mostrou que o caractere nulo no caminho da URL é recusado pelo Tomcat com a página 400 dele, antes da aplicação: o critério AC-05 e a spec foram restritos ao parâmetro de query antes da entrega (commits `5279fe4` e `0c3c17d`).
- A suíte passou a limitar o pool de conexões de cada contexto de teste (commit `11b9f08`): com o contexto do teste de upload por HTTP real, os pools somados passavam das 100 conexões do Postgres do Compose.

| Critério | Resultado | Prova |
|---|---|---|
| AC-01 | Aprovado | `input-error-responses.AC-01` |
| AC-02 | Aprovado | `input-error-responses.AC-02` |
| AC-03 | Aprovado | `input-error-responses.AC-03` |
| AC-04 | Aprovado | `input-error-responses.AC-04` |
| AC-05 | Aprovado | `input-error-responses.AC-05` |
| AC-06 | Aprovado | `input-error-responses.AC-06` |
| AC-07 | Aprovado | `input-error-responses.AC-07` |
| AC-08 | Aprovado | `input-error-responses.AC-08` |
| AC-09 | Aprovado | `input-error-responses.AC-09` |
