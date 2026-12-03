# Feature: base de autenticação, cadastro e envelope de erros

> Estado: entregue em 2026-12-03
> Tipo: retroativa
> Módulos: auth, users, shared

## Problema e escopo

O cadastro, a autenticação por tokens, a criação da conta no `users` e o envelope de erros existiam no código e nos testes sem registro de entrega. Este registro liga esse comportamento aos testes que o provam. Os critérios afirmam somente o que as asserções desses testes verificam; o restante das seções de spec referenciadas não fica provado por este registro.

### Incluído

- Registro, login, renovação com rotação, logout e `/auth/me`.
- Emissão e validação do access token e armazenamento do refresh token.
- Criação da conta no `users` a partir do evento de registro.
- Autenticação por Bearer na cadeia de segurança, healthcheck anônimo e CORS com a origem padrão.
- Envelope de erros do `shared` e verificação de limites entre módulos.

### Fora

- Rotas anônimas de RSVP e de lista de presentes (feature `auth-public-routes`).
- Bloqueio de conta inativa em `/auth/refresh` e `/auth/me` (feature `auth-inactive-account`).
- Pacote e módulo que declaram o principal autenticado (feature `shared-authenticated-user`).
- Perfil do usuário, inclusive a ordem entre aparar e validar o nome no cadastro (feature `users-profile`).
- Acesso à documentação OpenAPI (feature `api-docs-exposure`).
- Tamanho mínimo do segredo do JWT: há teste, mas as specs não o definem.
- Normalização do e-mail por HTTP, propagação da falha do listener a quem publica o evento, continuidade da cadeia no filtro JWT e o envelope de erros através da cadeia de segurança, exceto onde um critério o cita.
- Comportamento sem asserção em teste, como a duração configurada dos tokens, o algoritmo de assinatura, o custo do BCrypt, a resposta 403 e a precedência dos headers de IP.

## Referências

- Specs: [auth.md](../../specs/auth.md) §3 a §7 e §9 a §11; [users.md](../../specs/users.md) §5, §6 e §10; [shared.md](../../specs/shared.md) §2, §11 e §13; [api.md](../../specs/api.md) §3, §5, §6, §8 e §9
- ADRs: [ADR-001](../../adr/ADR-001-monolito-modular.md), [ADR-005](../../adr/ADR-005-auth-proprio.md)

## Critérios de aceite

- **AC-01** — `POST /api/v1/auth/register` sem token, com e-mail ainda não cadastrado e nome e senha válidos, responde 201 com `accessToken` não vazio, `refreshToken` de 64 caracteres, `expiresIn` maior que zero e `user.email` igual ao e-mail enviado.
- **AC-02** — O registro cria a conta no PostgreSQL: ela passa a ser encontrada pelo e-mail na API pública do `users`; o `user` devolvido traz o nome e o e-mail enviados e `id` igual ao `sub` do access token; um login seguinte com a mesma senha devolve access token com o mesmo `sub`.
- **AC-03** — No caso de uso de registro (provado sem a validação do DTO), o e-mail é convertido em minúsculas e aparado, e o nome é aparado, antes de a criação da conta ser pedida: `"  NOVO@Example.COM "` e `"  Nova  "` seguem como `novo@example.com` e `Nova`. O evento de registro leva o resultado do `PasswordEncoder` (BCrypt no teste, prefixo `$2a`), diferente da senha enviada.
- **AC-04** — Ao tratar o `UserRegisteredEvent`, o `users` pede a gravação imediata (com `flush`) de uma conta com o e-mail, o nome e o hash recebidos, status `ACTIVE` e `emailVerified` falso; uma violação de unicidade nessa gravação sai do listener sem alteração.
- **AC-05** — Registro com e-mail já cadastrado é recusado com `EMAIL_ALREADY_IN_USE` (409 em `POST /api/v1/auth/register`). Quando a verificação prévia detecta o e-mail, nenhum evento é publicado e nenhum refresh token é emitido. Quando a duplicidade só aparece como violação de integridade na criação da conta, a recusa é a mesma exceção de e-mail em uso.
- **AC-06** — Se a conta não puder ser lida depois da publicação do evento de registro, o registro falha e nenhum refresh token é emitido.
- **AC-07** — `POST /api/v1/auth/register` com o corpo `{"email":"sem-arroba"}` responde 422 `VALIDATION_ERROR`, com `details` apontando os campos `email` e `password`.
- **AC-08** — Com os limites padrão, cinco registros seguidos com o mesmo endereço em `X-Forwarded-For` respondem 201 e o sexto responde 429 `RATE_LIMITED`, com o header `Retry-After` numérico. Com o limite estourado, a recusa acontece sem consultar o `users`, publicar evento ou emitir refresh token.
- **AC-09** — `POST /api/v1/auth/login` sem token, com as credenciais de uma conta recém-registrada, responde 200 com `accessToken` não vazio e `user.email` da conta. No caso de uso (provado sem a validação do DTO), o e-mail é normalizado antes da consulta (`"  PESSOA@Example.com "` encontra `pessoa@example.com`), a tentativa passa pelo limite de login do IP e o access token identifica a conta.
- **AC-10** — `POST /api/v1/auth/login` com senha errada responde 401 `INVALID_CREDENTIALS`. Senha errada e e-mail inexistente produzem a mesma exceção de credenciais inválidas, com a mesma mensagem, e não emitem refresh token.
- **AC-11** — O login com a senha correta de uma conta que o `users` informa como inativa é recusado com a exceção de credenciais inválidas.
- **AC-12** — Com os limites padrão, dez tentativas de login seguidas do mesmo IP com e-mail inexistente são recusadas com 401 e a décima primeira com 429 `RATE_LIMITED`, com o header `Retry-After` numérico. Com o limite estourado, a recusa acontece sem consultar a conta nem emitir refresh token.
- **AC-13** — `POST /api/v1/auth/refresh` sem Bearer, com um refresh token válido de conta ativa, responde 200 com `accessToken` não vazio e um `refreshToken` diferente do apresentado. No caso de uso, o novo access token tem o mesmo `sub` e a resposta traz `id`, nome e e-mail da conta.
- **AC-14** — A rotação emite um refresh token diferente para o mesmo usuário e deixa o banco com um registro revogado e um novo; apresentar outra vez o token já rotacionado responde 401 `INVALID_REFRESH_TOKEN` em `POST /api/v1/auth/refresh`.
- **AC-15** — Um refresh token revogado, desconhecido ou expirado não é rotacionado: a operação falha com a exceção de refresh inválido (código `INVALID_REFRESH_TOKEN`); para token desconhecido a mensagem é `Refresh token inválido`. Quando a rotação recusa o token, a conta não é consultada.
- **AC-16** — O refresh token emitido tem 64 caracteres; o banco guarda o SHA-256 em hexadecimal dele, e não o valor puro, com expiração no futuro e sem revogação. Cada token identifica o usuário para o qual foi emitido.
- **AC-17** — `POST /api/v1/auth/logout` sem Bearer responde 401 `UNAUTHORIZED`; com Bearer e o refresh token no corpo responde 204, e depois disso `POST /api/v1/auth/refresh` com esse token responde 401 `INVALID_REFRESH_TOKEN`.
- **AC-18** — Revogar de novo um refresh token já revogado não gera erro, e ele continua revogado.
- **AC-19** — `GET /api/v1/auth/me` com access token válido de conta ativa responde 200 com o `id` e o `email` da conta; o caso de uso devolve `id`, nome e e-mail.
- **AC-20** — `GET /api/v1/auth/me` sem token responde 401 `UNAUTHORIZED`.
- **AC-21** — A consulta de identidade usada por `/auth/me`, feita para um identificador sem conta, é recusada com a exceção de token inválido (código `INVALID_TOKEN`).
- **AC-22** — O access token é um JWT assinado, de três segmentos, do qual o serviço recupera o identificador do usuário pelo `sub`; o payload contém `sub`, `iat` e `exp` e não contém `role`, `password` nem `email`.
- **AC-23** — Com a duração do access token configurada em 15 minutos, o `expiresIn` é 900 segundos.
- **AC-24** — São recusados com a exceção de token inválido: token assinado com outro segredo, token com a assinatura alterada, texto que não é um JWT e token expirado. Para o texto que não é um JWT, a exceção da biblioteca de JWT não é propagada.
- **AC-25** — Uma rota protegida sob `/api/v1`, chamada sem token, responde 401 no envelope de erro, com código `UNAUTHORIZED` e mensagem `Autenticação necessária`.
- **AC-26** — Com um Bearer malformado, uma rota protegida responde 401 `UNAUTHORIZED` com a mensagem `Access token inválido ou expirado`. O filtro JWT não autentica token malformado nem token assinado com outro segredo e registra o motivo no atributo de requisição `auth.error`.
- **AC-27** — Com access token válido, a rota protegida atende a requisição (200) com o usuário autenticado igual ao `sub` do token, sem criar sessão HTTP; o contexto de segurança fica vazio ao fim da requisição.
- **AC-28** — Sem header `Authorization`, ou com esquema diferente de Bearer, o filtro JWT não deixa autenticação no contexto de segurança; com `Basic`, não registra motivo de erro.
- **AC-29** — `GET /actuator/health` sem token responde 200 com `status` igual a `UP`.
- **AC-30** — Com a configuração padrão de CORS, o preflight `OPTIONS` com `Origin: http://localhost:5173` e método pedido `GET` responde 200 com `Access-Control-Allow-Origin` igual a essa origem; com `Origin: http://evil.example`, a resposta não tem esse header.
- **AC-31** — No `GlobalExceptionHandler`, em requisição que chega ao MVC (provado sem a cadeia de segurança), a falha de validação do corpo responde 422 no envelope de erro, com código `VALIDATION_ERROR`, mensagem `Requisição inválida` e `details` com `field` e `message`.
- **AC-32** — No `GlobalExceptionHandler`, em requisição que chega ao MVC (provado sem a cadeia de segurança), o corpo JSON ilegível responde 400 `MALFORMED_REQUEST`.
- **AC-33** — No `GlobalExceptionHandler`, em requisição que chega ao MVC (provado sem a cadeia de segurança), o método não suportado pelo caminho responde 405 `METHOD_NOT_ALLOWED` e o caminho sem recurso responde 404 `NOT_FOUND`.
- **AC-34** — No `GlobalExceptionHandler`, em requisição que chega ao MVC (provado sem a cadeia de segurança), uma `RuntimeException` não mapeada responde 500 `INTERNAL_ERROR` com a mensagem `Erro interno`, no lugar da mensagem da exceção.
- **AC-35** — No `GlobalExceptionHandler`, em requisição que chega ao MVC (provado sem a cadeia de segurança), uma exceção de domínio derivada de `ApiException` responde com o status, o código e a mensagem declarados por ela, no envelope de erro.
- **AC-36** — A verificação de módulos (`ApplicationModules.verify()`) passa: sem ciclo entre módulos e sem acesso a tipos não expostos.

## Cenários

| ID | Ação | Resultado esperado | AC |
|---|---|---|---|
| AV-01 | Registrar por HTTP, sem token, e chamar `/auth/me` com o access token recebido | 201 com `accessToken` não vazio, `refreshToken` de 64 caracteres, `expiresIn` positivo e o e-mail enviado; `/auth/me` responde 200 com o mesmo `id` e e-mail | AC-01, AC-19 |
| AV-02 | Registrar pelo caso de uso, contra o banco, e fazer login com a mesma senha | Conta encontrada pelo e-mail; `user` com nome, e-mail e `id` igual ao `sub`; refresh token de 64 caracteres; o login devolve o mesmo `sub` | AC-02 |
| AV-03 | Registrar com `"  NOVO@Example.COM "`, `"  Nova  "` e senha `senha1234`, com dependências simuladas e duração de 15 minutos | Evento com `novo@example.com`, `Nova` e hash BCrypt diferente da senha; resposta com o `sub` da conta, o refresh token emitido, `expiresIn` 900 e o resumo do usuário | AC-03, AC-23 |
| AV-04 | Entregar ao `users` um evento de registro | Gravação imediata de conta com e-mail, nome e hash recebidos, `ACTIVE` e e-mail não verificado | AC-04 |
| AV-05 | A gravação da conta viola a unicidade do e-mail | A mesma exceção sai do listener, sem alteração | AC-04 |
| AV-06 | `POST /auth/register` com um e-mail já registrado, de outro IP | 409 `EMAIL_ALREADY_IN_USE` | AC-05 |
| AV-07 | Registrar duas vezes o mesmo e-mail pelo caso de uso, contra o banco | A segunda falha com `EMAIL_ALREADY_IN_USE` | AC-05 |
| AV-08 | Registrar e-mail que a verificação prévia acusa como existente (simulado) | `EMAIL_ALREADY_IN_USE`; nenhum evento publicado e nenhum refresh token emitido | AC-05 |
| AV-09 | A criação da conta falha com violação de integridade depois da verificação prévia (simulado) | Exceção de e-mail em uso | AC-05 |
| AV-10 | Publicação do evento sem que a conta passe a existir (simulado) | O registro falha; nenhum refresh token emitido | AC-06 |
| AV-11 | `POST /auth/register` com `{"email":"sem-arroba"}` | 422 `VALIDATION_ERROR` com `details` para `email` e `password` | AC-07 |
| AV-12 | Seis registros seguidos, com e-mails distintos e o mesmo `X-Forwarded-For` | Cinco 201; o sexto 429 `RATE_LIMITED` com `Retry-After` numérico | AC-08 |
| AV-13 | Registrar com o limite estourado (simulado) | `RATE_LIMITED`; sem consulta ao `users`, evento ou refresh token | AC-08 |
| AV-14 | `POST /auth/login`, sem token, com as credenciais de uma conta recém-registrada | 200 com `accessToken` não vazio e o e-mail da conta | AC-09 |
| AV-15 | Login com `"  PESSOA@Example.com "` e a senha correta (simulado) | Limite de login consultado para o IP; access token da conta e refresh token emitido | AC-09 |
| AV-16 | `POST /auth/login` com senha errada | 401 `INVALID_CREDENTIALS` | AC-10 |
| AV-17 | Login, contra o banco, com senha errada e com e-mail inexistente | Exceção de credenciais inválidas nos dois, com a mesma mensagem | AC-10 |
| AV-18 | O mesmo, com dependências simuladas | Mesma exceção e mensagem; nenhum refresh token emitido | AC-10 |
| AV-19 | Login com a senha correta de conta informada como inativa (simulado) | Exceção de credenciais inválidas | AC-11 |
| AV-20 | Onze `POST /auth/login` seguidos do mesmo IP com e-mail inexistente | Dez 401; o décimo primeiro 429 `RATE_LIMITED` com `Retry-After` numérico | AC-12 |
| AV-21 | Onze logins seguidos do mesmo IP pelo caso de uso, com contagem no Redis e janela ampliada para o teste | Dez recusas de credenciais; a décima primeira falha com `RATE_LIMITED` | AC-12 |
| AV-22 | Login com o limite estourado (simulado) | `RATE_LIMITED`; sem consulta à conta nem refresh token | AC-12 |
| AV-23 | `POST /auth/refresh` sem Bearer com o token do registro, duas vezes | Primeiro 200 com access token e refresh token diferente; depois 401 `INVALID_REFRESH_TOKEN` | AC-13, AC-14 |
| AV-24 | Renovar pelo caso de uso, contra o banco, e reutilizar o token antigo | Refresh token diferente e mesmo `sub`; o reúso falha com a exceção de refresh inválido | AC-13, AC-14 |
| AV-25 | Renovar a sessão de uma conta existente (simulado) | Novo par para o mesmo usuário, com `id`, nome e e-mail | AC-13 |
| AV-26 | Emitir e rotacionar um refresh token, contra o banco | Token diferente para o mesmo usuário; dois registros, um deles revogado | AC-14 |
| AV-27 | Rotacionar um refresh token revogado | Exceção de refresh inválido | AC-15 |
| AV-28 | Rotacionar um refresh token desconhecido | Exceção de refresh inválido com a mensagem `Refresh token inválido` | AC-15 |
| AV-29 | Rotacionar um refresh token expirado | Exceção de refresh inválido | AC-15 |
| AV-30 | Renovar a sessão quando a rotação recusa o token (simulado) | `INVALID_REFRESH_TOKEN`; a conta não é consultada | AC-15 |
| AV-31 | Emitir um refresh token e ler o registro no banco | Token de 64 caracteres; um registro com o SHA-256 dele, expiração futura e sem revogação | AC-16 |
| AV-32 | Emitir refresh tokens para dois usuários | Cada token identifica o seu usuário | AC-16 |
| AV-33 | `POST /auth/logout` sem Bearer, depois com Bearer, e então renovar com o mesmo refresh token | 401 `UNAUTHORIZED`; 204; 401 `INVALID_REFRESH_TOKEN` | AC-17 |
| AV-34 | Logout pelo caso de uso, contra o banco, tentativa de renovação e segundo logout | A renovação é recusada; o segundo logout não gera erro | AC-17, AC-18 |
| AV-35 | Logout com um refresh token (simulado) | A revogação do token apresentado é pedida | AC-17 |
| AV-36 | Revogar duas vezes o mesmo refresh token, contra o banco | Sem erro; o token está revogado | AC-18 |
| AV-37 | Consultar a identidade de uma conta recém-registrada, contra o banco | `id`, nome e e-mail da conta | AC-19 |
| AV-38 | Consultar a identidade de um identificador sem conta, contra o banco | Recusa com código `INVALID_TOKEN` | AC-21 |
| AV-39 | Consultar a identidade de uma conta existente (simulado) | `id`, nome e e-mail | AC-19 |
| AV-40 | Consultar a identidade de um identificador sem conta (simulado) | Exceção de token inválido | AC-21 |
| AV-41 | `GET /auth/me` sem token | 401 `UNAUTHORIZED` | AC-20 |
| AV-42 | Emitir um access token e validá-lo | Três segmentos; válido, com o `sub` do usuário | AC-22 |
| AV-43 | Decodificar o payload de um access token | Contém `sub`, `iat` e `exp`; não contém `role`, `password` nem `email` | AC-22 |
| AV-44 | Consultar a duração com 15 minutos configurados | 900 segundos | AC-23 |
| AV-45 | Validar token assinado com outro segredo | Exceção de token inválido | AC-24 |
| AV-46 | Validar token com a assinatura alterada | Exceção de token inválido | AC-24 |
| AV-47 | Validar um texto que não é JWT | Exceção de token inválido, sem propagar a da biblioteca | AC-24 |
| AV-48 | Validar token emitido com duração zero | Exceção de token inválido | AC-24 |
| AV-49 | Rota protegida sem token | 401 `UNAUTHORIZED`, mensagem `Autenticação necessária` | AC-25 |
| AV-50 | Rota protegida com `Bearer nao-e-um-jwt` | 401 `UNAUTHORIZED`, mensagem `Access token inválido ou expirado` | AC-26 |
| AV-51 | Passar um Bearer malformado pelo filtro JWT | Sem autenticação; `auth.error` com `Access token inválido ou expirado` | AC-26 |
| AV-52 | Passar pelo filtro um token assinado com outro segredo | Sem autenticação; `auth.error` preenchido | AC-26 |
| AV-53 | Rota protegida com access token válido | 200 com o identificador do `sub`; nenhuma sessão | AC-27 |
| AV-54 | Passar um access token válido pelo filtro JWT | Autenticado com o identificador do `sub` durante a cadeia; contexto vazio depois | AC-27 |
| AV-55 | Requisição sem `Authorization` no filtro JWT | Nenhuma autenticação no contexto de segurança | AC-28 |
| AV-56 | Requisição com `Authorization: Basic` no filtro JWT | Sem autenticação e sem `auth.error` | AC-28 |
| AV-57 | `GET /actuator/health` sem token | 200 com `UP` | AC-29 |
| AV-58 | Preflight a partir da origem do front-end e de outra origem | A primeira é liberada (200); a segunda não recebe `Access-Control-Allow-Origin` | AC-30 |
| AV-59 | Corpo que viola a validação do DTO (handler isolado) | 422 `VALIDATION_ERROR`, mensagem `Requisição inválida`, `details` com o campo e a mensagem | AC-31 |
| AV-60 | Corpo JSON ilegível (handler isolado) | 400 `MALFORMED_REQUEST` | AC-32 |
| AV-61 | `GET` em um caminho que só aceita `POST` (handler isolado) | 405 `METHOD_NOT_ALLOWED` | AC-33 |
| AV-62 | `GET` em um caminho inexistente (handler isolado) | 404 `NOT_FOUND` | AC-33 |
| AV-63 | Handler lança `IllegalStateException` (handler isolado) | 500 `INTERNAL_ERROR`, mensagem `Erro interno` | AC-34 |
| AV-64 | Handler lança uma exceção de domínio com status 409 e código próprio (handler isolado) | 409 com o código e a mensagem da exceção | AC-35 |
| AV-65 | Executar a verificação de módulos | Passa | AC-36 |

## Mudança de contrato

Nenhuma.

## Questões em aberto

- Nenhuma.

## Plano

1. Ler os testes e as specs e escrever critérios apenas para o que as asserções verificam e as specs sustentam.
2. Acrescentar as tags aos testes, sem alterar a lógica deles.
3. Executar a suíte completa, commitar as tags, reexecutar sobre o commit e conferir o filtro por tag.

## Evidências

- Data: 2026-12-03
- Ambiente: `postgres`, `redis` e `rabbitmq` do Compose de pé; Java 21.0.13.1 e Maven 3.9.10
- Comando: `mvn -f apps/api/pom.xml test`
- Resultado: Tests run: 66, Failures: 0, Errors: 0, Skipped: 0 (BUILD SUCCESS)
- Commit ou PR verificado: `1f406b707cc3ff2f0cbfec7b8362f8408565813c` (`test: tag auth tests with acceptance criteria`), na branch `docs/second-brain`, com a árvore de trabalho limpa; a `main` (`98fb389`) era ancestral do commit, sem nada a rebasear
- Filtro por critério: `mvn -f apps/api/pom.xml test -Dgroups=auth-core.AC-01` no mesmo commit: Tests run: 1, Failures: 0, Errors: 0, Skipped: 0
- Todos os critérios juntos: `-Dgroups` com a expressão `auth-core.AC-01|...|auth-core.AC-36` no mesmo commit: Tests run: 63, Failures: 0, Errors: 0, Skipped: 0. Os outros 3 testes da suíte não têm tag deste registro: dois fixam rotas anônimas fora deste escopo e um trata do tamanho do segredo do JWT
- Migrações criadas: nenhuma
- Cenários `manual:` executados (desta feature e os não revogados de delivered/): não há

"Aprovado" abaixo significa que todos os testes com a tag do critério passaram na execução da suíte completa.

| Critério | Resultado | Prova |
|---|---|---|
| AC-01 | Aprovado | `auth-core.AC-01`, 1 teste (`AuthControllerIT`) |
| AC-02 | Aprovado | `auth-core.AC-02`, 1 teste (`AuthServiceIT`) |
| AC-03 | Aprovado | `auth-core.AC-03`, 1 teste (`AuthServiceTest`) |
| AC-04 | Aprovado | `auth-core.AC-04`, 2 testes (`UserRegisteredEventListenerTest`) |
| AC-05 | Aprovado | `auth-core.AC-05`, 4 testes (`AuthControllerIT`, `AuthServiceIT`, `AuthServiceTest`) |
| AC-06 | Aprovado | `auth-core.AC-06`, 1 teste (`AuthServiceTest`) |
| AC-07 | Aprovado | `auth-core.AC-07`, 1 teste (`AuthControllerIT`) |
| AC-08 | Aprovado | `auth-core.AC-08`, 2 testes (`AuthControllerIT`, `AuthServiceTest`) |
| AC-09 | Aprovado | `auth-core.AC-09`, 2 testes (`AuthControllerIT`, `AuthServiceTest`) |
| AC-10 | Aprovado | `auth-core.AC-10`, 3 testes (`AuthControllerIT`, `AuthServiceIT`, `AuthServiceTest`) |
| AC-11 | Aprovado | `auth-core.AC-11`, 1 teste (`AuthServiceTest`) |
| AC-12 | Aprovado | `auth-core.AC-12`, 3 testes (`AuthControllerIT`, `AuthServiceIT`, `AuthServiceTest`) |
| AC-13 | Aprovado | `auth-core.AC-13`, 3 testes (`AuthControllerIT`, `AuthServiceIT`, `AuthServiceTest`) |
| AC-14 | Aprovado | `auth-core.AC-14`, 3 testes (`AuthControllerIT`, `AuthServiceIT`, `RefreshTokenServiceIT`) |
| AC-15 | Aprovado | `auth-core.AC-15`, 4 testes (`RefreshTokenServiceIT`, `AuthServiceTest`) |
| AC-16 | Aprovado | `auth-core.AC-16`, 2 testes (`RefreshTokenServiceIT`) |
| AC-17 | Aprovado | `auth-core.AC-17`, 3 testes (`AuthControllerIT`, `AuthServiceIT`, `AuthServiceTest`) |
| AC-18 | Aprovado | `auth-core.AC-18`, 2 testes (`AuthServiceIT`, `RefreshTokenServiceIT`) |
| AC-19 | Aprovado | `auth-core.AC-19`, 3 testes (`AuthControllerIT`, `AuthServiceIT`, `AuthServiceTest`) |
| AC-20 | Aprovado | `auth-core.AC-20`, 1 teste (`AuthControllerIT`) |
| AC-21 | Aprovado | `auth-core.AC-21`, 2 testes (`AuthServiceIT`, `AuthServiceTest`) |
| AC-22 | Aprovado | `auth-core.AC-22`, 2 testes (`JwtServiceTest`) |
| AC-23 | Aprovado | `auth-core.AC-23`, 2 testes (`JwtServiceTest`, `AuthServiceTest`) |
| AC-24 | Aprovado | `auth-core.AC-24`, 4 testes (`JwtServiceTest`) |
| AC-25 | Aprovado | `auth-core.AC-25`, 1 teste (`SecurityConfigIT`) |
| AC-26 | Aprovado | `auth-core.AC-26`, 3 testes (`SecurityConfigIT`, `JwtAuthenticationFilterTest`) |
| AC-27 | Aprovado | `auth-core.AC-27`, 2 testes (`SecurityConfigIT`, `JwtAuthenticationFilterTest`) |
| AC-28 | Aprovado | `auth-core.AC-28`, 2 testes (`JwtAuthenticationFilterTest`) |
| AC-29 | Aprovado | `auth-core.AC-29`, 1 teste (`SecurityConfigIT`) |
| AC-30 | Aprovado | `auth-core.AC-30`, 1 teste (`SecurityConfigIT`) |
| AC-31 | Aprovado | `auth-core.AC-31`, 1 teste (`GlobalExceptionHandlerTest`) |
| AC-32 | Aprovado | `auth-core.AC-32`, 1 teste (`GlobalExceptionHandlerTest`) |
| AC-33 | Aprovado | `auth-core.AC-33`, 2 testes (`GlobalExceptionHandlerTest`) |
| AC-34 | Aprovado | `auth-core.AC-34`, 1 teste (`GlobalExceptionHandlerTest`) |
| AC-35 | Aprovado | `auth-core.AC-35`, 1 teste (`GlobalExceptionHandlerTest`) |
| AC-36 | Aprovado | `auth-core.AC-36`, 1 teste (`ApplicationModulesTest`) |
