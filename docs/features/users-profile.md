# Feature: consultar e atualizar o próprio perfil

> Estado: pronta para implementação  
> Módulo: `users`  
> Atualizado em: 2026-12-03

## Contexto a ler

- [Status do projeto](../status.md)
- [Spec do módulo users](../specs/users.md)
- [Contrato geral da API](../specs/api.md)
- [Convenções de implementação](../../AGENTS.md)
- Código atual: `apps/api/src/main/java/com/auxiliocasamento/users/` e `apps/api/src/main/java/com/auxiliocasamento/auth/api/AuthenticatedUser.java`

## Problema e resultado esperado

Após criar a conta e autenticar-se, a pessoa precisa consultar e editar seus dados básicos sem acessar dados de outro usuário. A entrega fecha o primeiro fluxo de perfil do módulo `users`, mantendo autenticação e credenciais sob responsabilidade de `auth`.

## Escopo

### Incluído

- `GET /api/v1/users/me` para consultar o perfil do usuário autenticado.
- `PATCH /api/v1/users/me` para alterar nome e avatar do usuário autenticado.
- Validação de entrada, resposta DTO e persistência de `updatedAt`.
- Migração Flyway para `avatar_url`, se a coluna ainda não existir no estado real das migrações.

### Fora desta entrega

- Exclusão de conta: depende da regra de transferência/arquivamento de eventos e proteção do último `OWNER`.
- Consulta de perfil de terceiros e `UserPublicApi`.
- Upload de imagem; este escopo recebe uma URL HTTPS conforme a spec atual.
- Alteração de e-mail, senha, status ou verificação de e-mail.

## Regras e critérios de aceite

- [ ] **AC-01** — Com Bearer válido, `GET /api/v1/users/me` retorna os dados do próprio usuário autenticado.
- [ ] **AC-02** — Sem autenticação válida, `GET` e `PATCH` respondem `401` com o envelope de erro padrão.
- [ ] **AC-03** — `PATCH` altera somente nome e avatar do usuário identificado pelo principal autenticado; o cliente não pode escolher outro `userId`.
- [ ] **AC-04** — Nome respeita os limites definidos em `UpdateProfileRequest`; entrada inválida retorna `422 VALIDATION_ERROR`.
- [ ] **AC-05** — Campo omitido preserva o valor atual; `avatarUrl: null` remove o avatar; `name: null` é inválido.
- [ ] **AC-06** — `avatarUrl`, quando informado como string, deve ser HTTPS e respeitar o limite de tamanho.
- [ ] **AC-07** — E-mail, hash de senha, status e `emailVerified` não podem ser alterados pelo PATCH; o hash nunca aparece na resposta.
- [ ] **AC-08** — Resposta de GET/PATCH usa `UserResponse` e reflete os valores persistidos.
- [ ] **AC-09** — `updatedAt` muda após atualização válida.

## Contrato e dados

- API: `GET /api/v1/users/me` → `200 UserResponse`; `PATCH /api/v1/users/me` com `UpdateProfileRequest` → `200 UserResponse`; validação → `422`.
- Persistência: adicionar `avatar_url VARCHAR(500)` via nova migração Flyway, caso ausente. Confirmar versões existentes antes de escolher o número da migração.
- Segurança: obter o identificador apenas de `AuthenticatedUser`; nunca aceitar ID do usuário no body ou query para estas rotas.
- Privacidade: não registrar nome, avatar ou outros dados de perfil em logs desnecessários.

## Plano de testes

Os nomes abaixo são identificadores planejados; os testes ainda não foram implementados.

| ID | Entrada/ação | Resultado esperado | Critério(s) | Teste planejado |
|---|---|---|---|---|
| AV-01 | `PATCH` com `{}` | Perfil permanece igual | AC-05, AC-08 | `UserControllerIT.patchEmptyBodyPreservesProfile` |
| AV-02 | `PATCH` com `{"name":"Ana"}` | Nome muda; avatar anterior permanece | AC-03, AC-05, AC-08 | `UserControllerIT.patchNamePreservesAvatar` |
| AV-03 | `PATCH` com `{"avatarUrl":null}` | Avatar fica `null`; nome anterior permanece | AC-03, AC-05, AC-08 | `UserControllerIT.patchNullAvatarRemovesAvatar` |
| AV-04 | `PATCH` com URL HTTPS válida | URL é persistida e retornada | AC-03, AC-06, AC-08 | `UserControllerIT.patchHttpsAvatarUrl` |
| AV-05 | `PATCH` com `{"name":null}` | `422 VALIDATION_ERROR`; perfil não muda | AC-04, AC-05 | `UserControllerIT.patchNullNameReturnsValidationError` |
| AV-06 | `PATCH` com nome blank, menor que 2 ou maior que 150 caracteres | `422 VALIDATION_ERROR`; perfil não muda | AC-04 | `UserControllerIT.patchInvalidNameReturnsValidationError` |
| AV-07 | `PATCH` com URL `http://...` | `422 VALIDATION_ERROR`; perfil não muda | AC-06 | `UserControllerIT.patchInsecureAvatarUrlReturnsValidationError` |
| AV-08 | `PATCH` com URL acima de 500 caracteres | `422 VALIDATION_ERROR`; perfil não muda | AC-06 | `UserControllerIT.patchOversizedAvatarUrlReturnsValidationError` |
| AV-09 | `PATCH` com campos extras `email`, `passwordHash`, `status` ou `emailVerified` | Campos não alteram a conta; hash não aparece na resposta | AC-03, AC-07 | `UserControllerIT.patchCannotChangeSensitiveFields` |
| AV-10 | GET/PATCH sem Bearer válido | `401` no envelope padrão | AC-02 | `UserControllerIT.profileEndpointsRequireAuthentication` |
| AV-11 | `GET` com Bearer de usuário A, existindo usuário B | Resposta contém somente os dados de A | AC-01, AC-03, AC-08 | `UserControllerIT.getMeReturnsAuthenticatedUser` |
| AV-12 | Atualização válida do perfil | `updatedAt` avança e os dados persistem no PostgreSQL | AC-08, AC-09 | `UserControllerIT.patchPersistsProfileAndUpdatesTimestamp` |

- Unitários de `UserService`: usuário inexistente; aplicação seletiva das alterações e atualização do timestamp.
- HTTP/API (`UserControllerIT`): executar os casos AV-01 a AV-11, incluindo envelope e formato do DTO.
- Integração com PostgreSQL/Compose: AV-03, AV-04 e AV-12 devem confirmar persistência real após a migração.
- Arquitetura: manter `users` sem dependência de internals de `auth`; consumir somente `AuthenticatedUser` exposto.
- Comandos: veja [guia de testes](../guides/testing.md).

## Plano de implementação

1. Validar migrações atuais e implementar DTO/mapeamento que distingam campo omitido de `null` explícito.
2. Implementar DTOs e operação de aplicação para ler/atualizar o usuário corrente.
3. Implementar controller fino usando principal autenticado e envelope de erro existente.
4. Adicionar migração, se necessária, e testes unitários e HTTP/integração.
5. Atualizar a spec `users.md` com o contrato implementado e registrar evidências abaixo.

## Decisões e questões em aberto

- **Decidido**: campo ausente em PATCH preserva o valor atual; `avatarUrl: null` limpa o avatar; `name: null` é inválido. A implementação precisa preservar a distinção entre ausência e `null` explícito nos campos.
- A spec atual inclui `avatarUrl` no request, mas o modelo atual não tem a coluna. Verificar migrations antes de criar nova migration.
- A spec atual não exige reautenticação para alterar nome/avatar; seguir assim salvo decisão explícita de produto.

## Progresso e evidências

- [x] Semântica de PATCH definida e registrada na spec.
- [ ] GET/PATCH implementados.
- [ ] Casos AV-01 a AV-12 implementados e executados; registrar resultado por ID.
- [ ] Migração validada no PostgreSQL do Compose, se aplicável.
- [ ] Spec e [status](../status.md) atualizados.
