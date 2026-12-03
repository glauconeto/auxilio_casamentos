# Feature: conta inativa não renova sessão

> Estado: entregue em 2026-12-03
> Tipo: feature
> Módulos: auth, users

## Problema e escopo

Uma conta com status diferente de `ACTIVE` não consegue fazer login, mas quem já tem tokens continua renovando a sessão e sendo reconhecido em `/auth/me`. Como cada renovação emite um refresh token novo, o acesso pode durar indefinidamente. O resultado esperado é que a sessão de uma conta inativa termine quando o access token já emitido expirar.

### Incluído

- Bloqueio de conta inativa em `/auth/refresh` e `/auth/me`.
- Prova do bloqueio já previsto no login e da validade do access token já emitido nas demais rotas.

### Fora

- Consulta de status no filtro JWT ou lista de access tokens revogados.
- Fluxos que mudam o status da conta. Quem criar um fluxo de suspensão deve revogar os refresh tokens da conta.
- Mudança nos valores de status do `users`.

## Referências

- Specs: [auth.md](../../specs/auth.md) §5, §6 e §9; [users.md](../../specs/users.md) §11
- ADR: [ADR-005](../../adr/ADR-005-auth-proprio.md)

## Critérios de aceite

- **AC-01** — `POST /api/v1/auth/login` com a senha correta de uma conta com status `SUSPENDED` ou `DELETED` responde 401 `INVALID_CREDENTIALS`, com a mesma mensagem da senha errada, sem emitir tokens.
- **AC-02** — `POST /api/v1/auth/refresh` com um refresh token ainda válido (não revogado e não expirado) de uma conta com status `SUSPENDED` ou `DELETED` responde 401 `INVALID_REFRESH_TOKEN`, com a mesma mensagem de um refresh token desconhecido; nenhum access token é devolvido e nenhum refresh token novo é persistido.
- **AC-03** — `GET /api/v1/auth/me` com um access token ainda válido de uma conta com status `SUSPENDED` ou `DELETED` responde 401 `INVALID_TOKEN`.
- **AC-04** — Um access token emitido antes de a conta ficar inativa continua aceito nas demais rotas autenticadas até expirar (no máximo 15 minutos após a emissão): por exemplo, `POST /api/v1/auth/logout` responde 204.
- **AC-05** — Para conta com status `ACTIVE`, `POST /api/v1/auth/refresh` continua respondendo 200 com tokens rotacionados e `GET /api/v1/auth/me` responde 200 com `id`, `name` e `email`.

## Cenários

Não há endpoint que mude o status: os testes o alteram direto no banco.

| ID | Ação | Resultado esperado | AC |
|---|---|---|---|
| AV-01 | Conta `SUSPENDED` faz login com a senha correta | 401 `INVALID_CREDENTIALS`, mesma mensagem da senha errada | AC-01 |
| AV-02 | Conta `DELETED` faz login com a senha correta | 401 `INVALID_CREDENTIALS`, mesma mensagem da senha errada | AC-01 |
| AV-03 | Registrar, marcar a conta como `SUSPENDED` e chamar refresh com o token recebido | 401 `INVALID_REFRESH_TOKEN`; a quantidade de refresh tokens da conta no banco não aumenta | AC-02 |
| AV-04 | O mesmo com a conta `DELETED` | 401 `INVALID_REFRESH_TOKEN`; nenhum refresh token novo no banco | AC-02 |
| AV-05 | `GET /auth/me` com access token válido de conta `SUSPENDED` | 401 `INVALID_TOKEN` | AC-03 |
| AV-06 | `GET /auth/me` com access token válido de conta `DELETED` | 401 `INVALID_TOKEN` | AC-03 |
| AV-07 | Com o access token emitido antes de a conta ficar `SUSPENDED`, chamar logout | 204 | AC-04 |
| AV-08 | Conta `ACTIVE` chama `/auth/me` e depois refresh | 200 nos dois; o refresh devolve um refresh token diferente do anterior | AC-05 |

## Mudança de contrato

- Antes: `auth.md` só exigia o bloqueio de conta inativa no login.
- Depois: refresh responde 401 `INVALID_REFRESH_TOKEN` e `/auth/me` responde 401 `INVALID_TOKEN` para conta inativa; access tokens já emitidos valem até expirar nas demais rotas; fluxos de suspensão devem revogar os refresh tokens; `UserSummary` passa a informar `active`.
- Motivo: sem o bloqueio no refresh, a conta inativa mantém acesso por tempo indefinido.

Aprovado pelo responsável pelo projeto em 2026-12-03

## Questões em aberto

Não impedem implementar nem testar, e nenhum critério as fixa:

- O refresh token apresentado por uma conta inativa deve ser revogado na recusa ou permanecer como estava (voltando a valer se a conta for reativada antes de ele expirar)? Hoje a recusa dentro da transação de `AuthService.refresh` desfaria a rotação.

## Plano

1. Incluir `active` em `UserSummary` e preenchê-lo em `UserService`.
2. Em `AuthService`, recusar conta inativa em `refresh` (`InvalidRefreshTokenException`) e em `me` (`InvalidTokenException`).
3. Atualizar `AuthServiceTest`: os testes de refresh e de `/auth/me` constroem `UserSummary`, que ganha um campo; acrescentar os casos de conta inativa.
4. Acrescentar os cenários de integração (HTTP contra o Compose), alterando o status pelo repositório do `users`, e aplicar as tags, inclusive nos testes de conta inativa no login e de rotação que já existem.
5. Executar a suíte completa.

## Evidências

- Data: 2026-12-03
- Ambiente: `postgres`, `redis` e `rabbitmq` do Compose de pé; suíte executada dentro de um contêiner `maven:3.9-eclipse-temurin-21` (Maven 3.9.16, Java 21.0.12.1) com `--network host`, cache `~/.m2` montado
- Comando: `docker run --rm --network host -v apps/api:/workspace -v ~/.m2:/root/.m2 -w /workspace maven:3.9-eclipse-temurin-21 mvn -B test`
- Resultado: Tests run: 105, Failures: 0, Errors: 0, Skipped: 0 (BUILD SUCCESS)
- Commit ou PR verificado: `f6d80b19ca247f7177bb4c9332e17cd26928c613` (`feat(auth): block inactive accounts on refresh and /auth/me (feature auth-inactive-account)`), branch `main`, árvore de trabalho limpa após o commit
- Filtro por critério: `docker run --rm --network host -v apps/api:/workspace -v ~/.m2:/root/.m2 -w /workspace maven:3.9-eclipse-temurin-21 mvn -B test -Dgroups='auth-inactive-account.AC-01|auth-inactive-account.AC-02|auth-inactive-account.AC-03|auth-inactive-account.AC-04|auth-inactive-account.AC-05|auth-inactive-account.AV-01|auth-inactive-account.AV-02|auth-inactive-account.AV-03|auth-inactive-account.AV-04|auth-inactive-account.AV-05|auth-inactive-account.AV-06|auth-inactive-account.AV-07|auth-inactive-account.AV-08'` no mesmo commit: Tests run: 14, Failures: 0, Errors: 0, Skipped: 0
- Migrações criadas: nenhuma
- Cenários `manual:` executados (desta feature e os não revogados de delivered/): não há (nenhum registro entregue declara `manual:`)

"Aprovado" abaixo significa que todos os testes com a tag do critério passaram na execução da suíte completa.

| Critério | Resultado | Prova |
|---|---|---|
| AC-01 | Aprovado | `auth-inactive-account.AC-01`, 2 testes (`AuthServiceTest`, `AuthControllerIT`) |
| AC-02 | Aprovado | `auth-inactive-account.AC-02`, 3 testes (`AuthServiceTest`, 2 `AuthControllerIT`) |
| AC-03 | Aprovado | `auth-inactive-account.AC-03`, 3 testes (`AuthServiceTest`, 2 `AuthControllerIT`) |
| AC-04 | Aprovado | `auth-inactive-account.AC-04`, 1 teste (`AuthControllerIT`) |
| AC-05 | Aprovado | `auth-inactive-account.AC-05`, 5 testes (2 `AuthServiceTest`, 2 `AuthControllerIT`, 1 `AuthServiceIT`) |
