# Feature: consultar e atualizar o próprio perfil

> Estado: bloqueada (aguarda a entrega de shared-authenticated-user)
> Tipo: feature
> Módulos: users, auth

## Problema e escopo

Após criar a conta e autenticar-se, a pessoa precisa consultar e editar os próprios dados básicos sem acessar dados de outra conta. A entrega fecha o primeiro fluxo de perfil do `users`, mantendo credenciais sob responsabilidade do `auth`.

### Incluído

- `GET /api/v1/users/me` e `PATCH /api/v1/users/me` (nome e avatar).
- `UserResponse` com `avatarUrl` e `createdAt`, e persistência do avatar.
- Nome aparado antes da validação também no cadastro.

### Fora

- Exclusão de conta (`DELETE /users/me`) e perfil de terceiros (`GET /users/:id`, `UserPublicApi`).
- Upload de imagem: o perfil recebe uma URL HTTPS.
- Alteração de e-mail, senha, status ou verificação de e-mail.
- Rate limiting dos endpoints autenticados e `X-Request-Id`.
- Resposta a `Content-Type` diferente de `application/json`.

## Referências

- Specs: [users.md](../../specs/users.md) §2 a §5 e §9; [auth.md](../../specs/auth.md) §4 a §7; [api.md](../../specs/api.md) §3, §6, §7 e §13; [shared.md](../../specs/shared.md) §2 e §13
- ADR: [ADR-007](../../adr/ADR-007-principal-autenticado-no-shared.md)
- Depende de: feature `shared-authenticated-user`

## Critérios de aceite

- **AC-01** — Com Bearer válido, `GET /api/v1/users/me` responde 200 com os dados da conta identificada pelo token, e de nenhuma outra.
- **AC-02** — `GET` e `PATCH /api/v1/users/me` sem token, com token malformado ou com token expirado respondem 401 `UNAUTHORIZED` no envelope `{error:{code,message,details}}`.
- **AC-03** — `PATCH /api/v1/users/me` altera somente `name` e `avatarUrl` da conta do token e responde 200; nenhum parâmetro ou campo permite escolher outra conta.
- **AC-04** — No `PATCH`, os espaços das pontas de `name` são removidos antes de validar e o valor aparado é o persistido; ele deve ter de 2 a 255 caracteres. Em branco, com menos de 2 ou mais de 255 caracteres: 422 `VALIDATION_ERROR`, com `details` apontando o campo `name`, e nada é alterado, nem o `avatarUrl` enviado junto.
- **AC-05** — No `PATCH`, campo ausente preserva o valor atual (`{}` não altera nada); `avatarUrl: null` remove o avatar; `name: null` responde 422 `VALIDATION_ERROR` no campo `name`.
- **AC-06** — `avatarUrl` enviado como string deve ser URI parseável, com esquema `https`, host não vazio e no máximo 500 caracteres. Caso contrário, inclusive `""`: 422 `VALIDATION_ERROR` com `details` apontando o campo `avatarUrl`, e nada é alterado.
- **AC-07** — Campos `email`, `password`, `passwordHash`, `status` e `emailVerified` no corpo do `PATCH` são ignorados (200) e não alteram a conta; `passwordHash` nunca aparece em resposta.
- **AC-08** — A resposta de `GET` e `PATCH` tem exatamente `id`, `email`, `name`, `status`, `emailVerified`, `avatarUrl` e `createdAt`, com os valores persistidos; `avatarUrl` está sempre presente, com `null` quando não há avatar; `createdAt` é ISO-8601 em UTC, com sufixo `Z`.
- **AC-09** — Após um `PATCH` que muda algum valor, `updated_at` da conta no banco avança; após um `PATCH` válido que não muda nenhum valor (`{}`, valores iguais ou o mesmo nome com espaços nas pontas), `updated_at` permanece igual.
- **AC-10** — `PATCH` com JSON malformado responde 400 `MALFORMED_REQUEST`, e nada é alterado.
- **AC-11** — Com access token válido de uma conta que não existe mais, `GET` e `PATCH /api/v1/users/me` (com corpo válido) respondem 401 `INVALID_TOKEN`.
- **AC-12** — Com access token ainda não expirado de uma conta `SUSPENDED` ou `DELETED`, `GET` e `PATCH /api/v1/users/me` funcionam como para uma conta ativa (200); `status` informa o valor atual e o `PATCH` não o altera.
- **AC-13** — Em `POST /api/v1/auth/register`, os espaços das pontas de `name` são removidos antes de validar: em branco, com menos de 2 ou mais de 255 caracteres após o corte responde 422 `VALIDATION_ERROR` no campo `name` e nenhuma conta é criada; de 2 a 255 caracteres responde 201 e o nome é persistido aparado.
- **AC-14** — Com os endpoints de perfil no módulo `users`, a verificação de módulos (`ApplicationModules.verify()`) passa e o `users` não depende do `auth`.

## Cenários

| ID | Ação | Resultado esperado | AC |
|---|---|---|---|
| AV-01 | `PATCH` com `{}` em conta com nome e avatar | 200; nome e avatar permanecem iguais | AC-05, AC-08 |
| AV-02 | `PATCH` com `{"name":"Ana"}` em conta com avatar | 200; o nome muda e o avatar anterior permanece | AC-03, AC-05, AC-08 |
| AV-03 | `PATCH` com `{"avatarUrl":null}` em conta com avatar | 200 com `"avatarUrl": null`; o nome permanece; o avatar some do banco | AC-03, AC-05, AC-08 |
| AV-04 | `PATCH` com `{"avatarUrl":"https://exemplo.com/foto.png"}` | 200; a URL é persistida e devolvida também no `GET` seguinte | AC-03, AC-06, AC-08 |
| AV-05 | `PATCH` com `{"name":null}` | 422 `VALIDATION_ERROR` no campo `name`; o perfil não muda | AC-04, AC-05 |
| AV-06 | `PATCH` com nome em branco, com 1 caractere e com 256 caracteres | 422 `VALIDATION_ERROR` no campo `name` em cada caso; o perfil não muda | AC-04 |
| AV-07 | `PATCH` com `avatarUrl` iniciada por `http://` | 422 `VALIDATION_ERROR` no campo `avatarUrl`; o perfil não muda | AC-06 |
| AV-08 | `PATCH` com URL `https` de 501 caracteres | 422 `VALIDATION_ERROR` no campo `avatarUrl`; o perfil não muda | AC-06 |
| AV-09 | `PATCH` com `email`, `password`, `passwordHash`, `status` e `emailVerified` diferentes dos atuais | 200; esses valores não mudam no banco, o login com a senha anterior continua funcionando e o hash não aparece na resposta | AC-03, AC-07 |
| AV-10 | `GET` e `PATCH` sem token, com token malformado e com token expirado | 401 `UNAUTHORIZED` no envelope padrão em todos os casos | AC-02 |
| AV-11 | `GET` com o token do usuário A, existindo o usuário B | 200 somente com os dados de A | AC-01, AC-03, AC-08 |
| AV-12 | `PATCH` que muda o nome, com leitura posterior no PostgreSQL | O nome está persistido e `updated_at` avançou | AC-08, AC-09 |
| AV-13 | `PATCH` com `{"name":"  Ana Silva  "}` | 200 com `"Ana Silva"`, também persistido | AC-04 |
| AV-14 | `PATCH` com `{"name":"  a  "}` | 422 `VALIDATION_ERROR` no campo `name`; o perfil não muda | AC-04 |
| AV-15 | `PATCH` com nome de 2 caracteres e com nome de 255 caracteres cercado de espaços | 200 nos dois; o nome persistido é o aparado | AC-04 |
| AV-16 | `PATCH` com `{"avatarUrl":""}` em conta com avatar | 422 `VALIDATION_ERROR` no campo `avatarUrl`; o avatar permanece | AC-06 |
| AV-17 | `PATCH` com `avatarUrl` igual a `https://`, `https:///foto.png`, `https://exemplo.com/a b.png` e `foto.png` | 422 `VALIDATION_ERROR` no campo `avatarUrl` em cada caso | AC-06 |
| AV-18 | `PATCH` com URL `https` de exatamente 500 caracteres | 200; a URL é persistida inteira | AC-06 |
| AV-19 | `PATCH` com o corpo `{"name":` | 400 `MALFORMED_REQUEST`; o perfil não muda | AC-10 |
| AV-20 | `GET` e `PATCH` com `{"name":"Ana"}` usando token válido de um identificador sem conta | 401 `INVALID_TOKEN` nos dois | AC-11 |
| AV-21 | Marcar a conta como `SUSPENDED` (e, em outro caso, `DELETED`) no banco e usar o token já emitido em `GET` e em um `PATCH` de nome | 200 nos dois; `status` mostra o valor marcado e não muda | AC-12 |
| AV-22 | `PATCH` com `{}` e com os valores atuais, o nome cercado de espaços | 200; `updated_at` não muda | AC-09 |
| AV-23 | Registrar com o nome `"  Maria  "` e consultar `GET /users/me` | 201 e depois 200, ambos com `"Maria"` | AC-13 |
| AV-24 | Registrar com o nome `"  a  "` e com um nome só de espaços | 422 `VALIDATION_ERROR` no campo `name`; nenhuma conta é criada | AC-13 |
| AV-25 | Registrar com nome de 255 caracteres cercado de espaços e com nome de 256 caracteres | 201 com o nome aparado no primeiro; 422 no segundo | AC-13 |
| AV-26 | `GET` de uma conta recém-registrada | 200 com exatamente os sete campos; `avatarUrl` presente e `null`; `createdAt` terminado em `Z`; sem `passwordHash` | AC-08 |
| AV-27 | `PATCH` com nome válido e `avatarUrl` inválida no mesmo corpo | 422 `VALIDATION_ERROR`; nem o nome nem o avatar mudam | AC-04, AC-06 |
| AV-28 | Executar a verificação de módulos e listar as dependências do `users` | A verificação passa; nenhuma dependência aponta para o `auth` | AC-14 |

## Mudança de contrato

- Antes: `UpdateProfileRequest` limitava o nome a 150 caracteres; a spec ao mesmo tempo expunha `status` e `emailVerified` no `UserResponse` e proibia expô-los; `avatarUrl` e `createdAt` ficavam fora do bloco do DTO; "URL HTTPS válida" não tinha regra; `updatedAt` mudava em qualquer PATCH; conta inexistente em `/users/me` não estava prevista; o cadastro aparava o nome depois de validar.
- Depois: nome de 2 a 255 caracteres, aparado antes de validar no PATCH e no cadastro; `UserResponse` com sete campos, `status` e `emailVerified` somente leitura; regra executável para `avatarUrl`; 400 para JSON malformado; 401 `INVALID_TOKEN` para conta inexistente em `/users/me` (404 segue para `/users/:id`); `updatedAt` muda só quando algum valor muda.
- Motivo: eliminar as contradições entre spec, registro e banco antes de implementar. A permanência de `status` e `emailVerified` na resposta será reavaliada quando o módulo `users` for finalizado.

Aprovado pelo responsável pelo projeto em 2026-12-03

## Questões em aberto

Não impedem implementar nem testar depois de desbloqueada, e nenhum critério as fixa:

- `name` ou `avatarUrl` com tipo JSON diferente de string: deve ser recusado? Por padrão o desserializador converte número em texto e recusa objeto com 400.
- Outros campos desconhecidos no corpo do `PATCH` (além de `email`, `password`, `passwordHash`, `status` e `emailVerified`): ignorar ou recusar?

## Plano

1. Criar nova migração Flyway que acrescenta `avatar_url VARCHAR(500)` opcional a `users` (número escolhido na implementação, olhando `db/migration`) e mapear o campo na entidade.
2. Ampliar `UserResponse` com `avatarUrl` e `createdAt` (a entidade usa `OffsetDateTime`; a resposta sai em UTC).
3. Modelar o corpo do PATCH distinguindo campo ausente de `null`: um record comum não distingue; uma classe com campos `Optional` e setters distingue e permite 422 por Bean Validation. Validar `avatarUrl` com validador próprio: `@URL(protocol = "https")` aceita `""` e `https://`.
4. Implementar a operação de consulta e atualização no `UserService`, com a exceção 401 `INVALID_TOKEN` própria do `users` estendendo `ApiException`.
5. Criar o controller fino em `users/api` usando `AuthenticatedUser` do `shared`, com as anotações OpenAPI.
6. Aparar `name` em `RegisterRequest` antes da validação.
7. Criar `UserServiceTest` e `UserControllerIT` e aplicar as tags. Nenhum teste existente precisa mudar de sentido; os de registro continuam válidos.
8. Executar a suíte completa.

## Retomada

- Branch: ainda não criada
- Último commit: nenhum de implementação
- AC verdes (comando e resultado): nenhum
- Arquivos não commitados: nenhum
- Próxima ação: após a entrega de `shared-authenticated-user`, passar a `pronta` e começar pelo passo 1
- Bloqueio: `AuthenticatedUser` ainda está no `auth`, e importá-lo no `users` cria ciclo entre módulos; destrava com a entrega de `shared-authenticated-user`

## Evidências

Preencher na entrega.
