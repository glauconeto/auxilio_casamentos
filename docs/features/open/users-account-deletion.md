# Feature: excluir a própria conta

> Estado: pronta
> Tipo: feature
> Módulos: users, events (só a migração da FK)

## Problema e escopo

A pessoa titular dos dados precisa excluir a própria conta (LGPD), mas `DELETE /api/v1/users/me` ainda não existe. O evento pode ser conduzido por mais de uma pessoa e o banco hoje apaga o evento inteiro em cascata quando a conta some — a exclusão precisa remover de fato a linha da conta, bloquear enquanto a pessoa for titular de um evento e nunca destruir o trabalho de outras pessoas.

### Incluído

- `DELETE /api/v1/users/me` com confirmação de senha: 204 na remoção, 401 para senha incorreta, 409 para titularidade de evento e 422 para corpo inválido.
- Porta `EventOwnershipQuery` em `users/api`, implementada pelo `events` quando existir; sem implementação, ninguém é titular.
- `UserDeletedEvent` (`userId`) publicado na mesma transação, antes do `DELETE` da linha.
- Migração que troca `events.owner_id` de `ON DELETE CASCADE` para `ON DELETE RESTRICT`.
- Cascata dos refresh tokens pelo banco.

### Fora

- Transferência de titularidade, exclusão de evento, `event_members` e a implementação da porta pelo `events` (features do módulo `events`).
- Listener de `notifications` que anonimiza `recipient_email` no `notification_log`.
- `GET /users/:id` (perfil de terceiros) e `UserPublicApi`.
- Reavaliação do status `DELETED` e da permanência de `status`/`emailVerified` na resposta (revisão final de `users`).

## Referências

- Specs: [users.md](../../specs/users.md) §3, §4, §5 (regra 3), §7 e §9; [auth.md](../../specs/auth.md) §3 e §6; [shared.md](../../specs/shared.md) §12
- ADR: [ADR-008](../../adr/ADR-008-exclusao-de-conta-e-posse-de-evento.md)
- Convenções: [AGENTS.md](../../../AGENTS.md) §3.2 e §5

## Critérios de aceite

- **AC-01** — Com Bearer válido e a senha correta, `DELETE /api/v1/users/me` responde 204; a linha da conta e os refresh tokens dela deixam de existir no banco, e `GET /users/me` com o access token anterior responde 401 `INVALID_TOKEN`.
- **AC-02** — Senha incorreta responde 401 `INVALID_CREDENTIALS` com a mesma mensagem de credenciais inválidas do login; conta e refresh tokens permanecem.
- **AC-03** — Sem Bearer válido a cadeia responde 401 `UNAUTHORIZED`; corpo `{}` ou `password` em branco ou só de espaços responde 422 `VALIDATION_ERROR` no campo `password`; nada é removido.
- **AC-04** — Se a pessoa é titular de algum evento, `DELETE` responde 409 `ACCOUNT_OWNS_EVENTS` antes de tocar no banco; conta, refresh tokens e evento permanecem.
- **AC-05** — Se a titularidade surgir entre a verificação e o `DELETE` (evento inserido direto no banco), a violação da FK `RESTRICT` também responde 409 `ACCOUNT_OWNS_EVENTS`, e nada é removido.
- **AC-06** — A exclusão publica `UserDeletedEvent` com o `userId` da conta, dentro da transação e antes do `DELETE` da linha.
- **AC-07** — A migração troca a FK de `events.owner_id` para `ON DELETE RESTRICT`: com evento da pessoa no banco, remover a linha da conta por SQL falha com violação de chave estrangeira; sem evento, funciona.

## Cenários

Todas as chamadas usam Bearer da própria conta, salvo indicação.

| ID | Ação | Resultado esperado | AC |
|---|---|---|---|
| AV-01 | Registrar, chamar `DELETE /users/me` com a senha correta e consultar `GET /users/me` depois | 204; linha e refresh tokens ausentes no banco; `GET` seguinte → 401 `INVALID_TOKEN` | AC-01 |
| AV-02 | `DELETE /users/me` com senha errada | 401 `INVALID_CREDENTIALS`; conta intacta e login com a senha correta continua funcionando | AC-02 |
| AV-03 | `DELETE /users/me` sem header `Authorization` | 401 `UNAUTHORIZED` no envelope da cadeia | AC-03 |
| AV-04 | `DELETE /users/me` com corpo `{}`, com `password` vazio e com `password` só de espaços | 422 `VALIDATION_ERROR` no campo `password` em cada caso; nada removido | AC-03 |
| AV-05 | Porta de titularidade respondendo "titular" (teste unitário com stub) | 409 `ACCOUNT_OWNS_EVENTS` sem remover nada | AC-04 |
| AV-06 | Inserir um evento com `owner_id` da conta direto no banco e chamar `DELETE /users/me` | 409 `ACCOUNT_OWNS_EVENTS` pela violação da FK; conta, refresh tokens e evento intactos | AC-05 |
| AV-07 | Publicar evento durante a exclusão | `UserDeletedEvent` recebido com o `userId` da conta removida | AC-06 |
| AV-08 | Com evento no banco, remover `users` por SQL direto; e `DELETE /users/me` do titular | violação de FK `RESTRICT` nos dois; sem evento, a remoção funciona | AC-07 |

## Mudança de contrato

- Antes: `users.md` §4 e §9 citam `CANNOT_DELETE_LAST_OWNER` e `CannotDeleteLastOwnerException` como nomes provisórios; o 401 de senha incorreta no `DELETE` não tem código; `events.owner_id` está em `ON DELETE CASCADE`; a porta de titularidade não tem nome.
- Depois: código `ACCOUNT_OWNS_EVENTS` com `CannotDeleteEventOwnerException`; 401 `INVALID_CREDENTIALS` para senha incorreta; FK `events.owner_id` em `ON DELETE RESTRICT`; porta `EventOwnershipQuery` em `users/api`, com ausência de implementação significando "não titular".
- Motivo: "last owner" descreve errado a condição (qualquer titularidade bloqueia, mesmo com outros `OWNER`); o código do 401 precisa ser observável; e o banco deve impedir a perda do evento mesmo que a verificação da aplicação falhe (ADR-008).

Aprovado pelo responsável pelo projeto em 2026-12-03

## Questões em aberto

- Nenhuma.

## Plano

1. Migração V5: trocar a FK de `events.owner_id` para `ON DELETE RESTRICT`.
2. Porta `EventOwnershipQuery` (`users/api`) e injeção opcional no `UserService` (`ObjectProvider`; ausente = não titular).
3. `CannotDeleteEventOwnerException` (409 `ACCOUNT_OWNS_EVENTS`) em `users/application`.
4. `DeleteAccountRequest` (`password`) em `users/dto`, com `@NotBlank`.
5. `UserService.deleteAccount`: carregar a conta (401 `INVALID_TOKEN`), conferir a senha com o `PasswordEncoder` do `shared` (401 `INVALID_CREDENTIALS`), consultar a porta (409), publicar `UserDeletedEvent`, remover e tratar a violação da FK como 409.
6. `DELETE /users/me` no `UserController` com as anotações OpenAPI.
7. Testes: unitários no `UserServiceTest` (senha, porta, evento, corrida) e de integração no `UserControllerIT` (contrato HTTP, cascata, 409 pela FK), com as tags.
8. Executar a suíte completa e o cenário de migração.

## Retomada

- Branch: main
- Último commit: `a5494e6` (`docs(spec): settle account deletion error codes and ownership port (feature users-account-deletion)`)
- AC verdes (comando e resultado): nenhum
- Arquivos não commitados: feature e link no status
- Próxima ação: passo 1 do plano (migração V5)
- Bloqueio: nenhum

## Evidências

Preencher na entrega.
