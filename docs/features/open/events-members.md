# Feature: Casal como membros do evento (papel único e convite por link)

> Estado: proposta
> Tipo: feature
> Módulos: events, users, auth

## Problema e escopo

No MVP, quem organiza o casamento é o casal. Os convidados acessam apenas pelos links públicos de RSVP e lista de presentes, que pertencem aos módulos `guests` e `registry`. Os papéis `ASSESSOR`, `COLLABORATOR` e `VENDOR` complicam a autorização sem atender ninguém agora. A outra pessoa do casal precisa entrar no evento sem que um e-mail digitado errado dê acesso a um estranho e sem depender de envio de e-mail.

### Incluído

- Papel único `OWNER` em `event_members`, com no máximo 2 membros por evento. Todo membro lê e altera o evento; só o titular (`owner_id`) o apaga.
- Convite por link: gerar (`POST /events/{id}/invites`), revogar (`DELETE /events/{id}/invites`), prévia (`GET /invites/{token}`) e aceite (`POST /invites/{token}/accept`), todos autenticados.
- Lista de membros (`GET /events/{id}/members`), com nome e avatar vindos da `UserPublicApi` do `users`.
- Saída do próprio evento (`DELETE /events/{id}/members/me`): a titularidade passa ao outro membro; o membro único não sai.
- Remoção dos papéis `ASSESSOR`, `COLLABORATOR` e `VENDOR` das specs e do código.

### Fora

- Convidados (`guests`) e lista de presentes (`registry`): seguem com seus links públicos.
- Envio do convite por e-mail ou WhatsApp pelo sistema: o link é copiado e enviado pelo próprio membro.
- Remover outro membro, trocar papel e rota explícita de transferência de titularidade.
- Volta de papéis com permissões diferentes (cerimonialista, padrinhos, fornecedores).

## Referências

- Spec: [events.md](../../specs/events.md) §2 a §7, §9 e §10; [users.md](../../specs/users.md) §4, §5 e §11; [auth.md](../../specs/auth.md) §2 e §7; [guests.md](../../specs/guests.md), [budget.md](../../specs/budget.md), [tasks.md](../../specs/tasks.md), [registry.md](../../specs/registry.md) e [notifications.md](../../specs/notifications.md) nas tabelas de papel mínimo e eventos
- ADR: ADR-008; ADR novo para o papel único no MVP

## Critérios de aceite

- **AC-01** — O banco só aceita `OWNER` em `event_members.role` (`CHECK`), e a coluna de entrada do membro passa a se chamar `joined_at`.
- **AC-02** — Qualquer membro do evento recebe 200 em `GET /api/v1/events/{id}`. Revoga: events-core.AC-10. Revoga: events-core.AV-14. Revoga: events-core.AV-15
- **AC-03** — Qualquer membro do evento altera o evento com `PATCH /api/v1/events/{id}` (200); só o titular (`owner_id`) o apaga com `DELETE /api/v1/events/{id}` (204), e o outro membro recebe 403 `NOT_EVENT_OWNER` sem que nada seja apagado. Revoga: events-core.AC-13. Revoga: events-core.AV-21
- **AC-04** — `GET /api/v1/events` lista também o evento em que a pessoa entrou por convite. Revoga: events-core.AV-09
- **AC-05** — `POST /api/v1/events/{id}/invites` por membro, em evento com 1 membro, responde 201 com `token` (opaco, 43 caracteres base64url) e `expiresAt` (7 dias depois, configurável em `app.events.invite-ttl-days`); o banco guarda só o hash SHA-256 do token; gerar outro convite invalida o anterior.
- **AC-06** — `POST /api/v1/events/{id}/invites` em evento que já tem 2 membros responde 409 `EVENT_FULL` e não cria convite.
- **AC-07** — `DELETE /api/v1/events/{id}/invites` por membro responde 204 e invalida o convite pendente; sem convite pendente, também 204.
- **AC-08** — `GET /api/v1/invites/{token}` autenticado responde 200 com `eventTitle`, `weddingDate`, `invitedBy` (nome de quem gerou) e `expiresAt`, sem alterar nada.
- **AC-09** — `GET` e `POST .../accept` de `/api/v1/invites/{token}` com token inexistente, vencido, revogado, substituído ou já usado respondem 404 `INVITE_NOT_FOUND`.
- **AC-10** — `POST /api/v1/invites/{token}/accept` por quem não é membro responde 200 com o `EventResponse`; a pessoa vira membro `OWNER` sem ser titular, e o convite deixa de valer.
- **AC-11** — Aceitar convite de evento de que a pessoa já é membro (inclusive quem gerou) responde 409 `ALREADY_MEMBER`, e o convite continua valendo; aceitar quando o evento já tem 2 membros responde 409 `EVENT_FULL`.
- **AC-12** — `GET /api/v1/events/{id}/members` por membro responde 200 com um array, em ordem de entrada, de `userId`, `name`, `avatarUrl`, `owner` (verdadeiro só para o titular) e `joinedAt`, sem e-mail.
- **AC-13** — `DELETE /api/v1/events/{id}/members/me` responde 204 e remove a participação; se quem sai é o titular, `owner_id` passa ao outro membro na mesma transação.
- **AC-14** — O membro único de um evento recebe 409 `LAST_MEMBER` ao tentar sair, e nada muda.
- **AC-15** — As rotas de convite e de membros de `/api/v1/events/{id}` respondem 404 `EVENT_NOT_FOUND` para quem não é membro e para evento inexistente; sem token, todas as rotas desta feature respondem 401.
- **AC-16** — Com outro membro no evento, o titular continua recebendo 409 `ACCOUNT_OWNS_EVENTS` ao excluir a conta; depois de sair do evento, a exclusão responde 204 e o outro membro passa a titular. O membro não titular exclui a conta normalmente, e o evento continua com o titular.
- **AC-17** — `ApplicationModules.verify()` passa; o `users` não depende do `events`.

## Cenários

| ID | Ação | Resultado esperado | AC |
|---|---|---|---|
| AV-01 | Inserir `event_members` com `role = 'VENDOR'` por SQL; consultar o catálogo | a inserção viola o `CHECK`; a coluna `joined_at` existe e `invited_at` não | AC-01 |
| AV-02 | Bia aceita convite do evento de Ana e chama `GET /events/{id}` | 200 com o evento | AC-02 |
| AV-03 | Bia (membro não titular) chama `PATCH` com novo título e depois `DELETE` | `PATCH` 200 com o título novo; `DELETE` 403 `NOT_EVENT_OWNER` e o evento continua no banco | AC-03 |
| AV-04 | Ana (titular) chama `DELETE /events/{id}` com Bia como membro | 204; evento, membros e convite somem | AC-03 |
| AV-05 | Bia aceita convite e chama `GET /events` | o evento de Ana aparece na lista de Bia | AC-04 |
| AV-06 | Ana gera convite em evento só dela | 201; token de 43 caracteres base64url; `expiresAt` 7 dias à frente; no banco, o hash SHA-256 e não o token | AC-05 |
| AV-07 | Ana gera dois convites seguidos; Bia tenta a prévia com o primeiro token | o primeiro responde 404 `INVITE_NOT_FOUND`; o segundo, 200 | AC-05, AC-09 |
| AV-08 | Com Ana e Bia no evento, Ana gera convite | 409 `EVENT_FULL`; nenhum convite no banco | AC-06 |
| AV-09 | Ana revoga o convite e Bia tenta aceitar; Ana revoga de novo sem convite pendente | aceite 404 `INVITE_NOT_FOUND`; as duas revogações 204 | AC-07, AC-09 |
| AV-10 | Bia abre a prévia do convite de Ana | 200 com título, data, `invitedBy` = nome de Ana e `expiresAt`; Bia continua sem ser membro | AC-08 |
| AV-11 | Prévia e aceite com token inventado e com convite vencido (`expires_at` no passado, ajustado no banco) | 404 `INVITE_NOT_FOUND` nos quatro casos | AC-09 |
| AV-12 | Bia aceita o convite e tenta aceitar de novo com o mesmo token | 200 com o evento e Bia membro `OWNER` não titular; depois 404 `INVITE_NOT_FOUND` | AC-10, AC-09 |
| AV-13 | Ana tenta aceitar o próprio convite | 409 `ALREADY_MEMBER`; Bia consegue aceitar depois | AC-11 |
| AV-14 | Ana gera convite; um segundo membro `OWNER` é inserido no banco (simula a corrida de dois aceites); Carla aceita o convite | 409 `EVENT_FULL`; Carla não vira membro | AC-11 |
| AV-15 | `GET /events/{id}/members` com Ana e Bia | array com Ana (`owner: true`) e depois Bia (`owner: false`), cada um com `userId`, `name`, `avatarUrl` e `joinedAt`, sem `email` | AC-12 |
| AV-16 | Ana (titular) sai do evento com Bia como membro | 204; Bia passa a titular (`owner_id`); Ana recebe 404 `EVENT_NOT_FOUND` no `GET` | AC-13 |
| AV-17 | Bia (não titular) sai do evento | 204; Ana continua titular e única membro | AC-13 |
| AV-18 | Ana, sozinha, tenta sair do evento | 409 `LAST_MEMBER`; continua membro e titular | AC-14 |
| AV-19 | Carla (não membro) chama gerar e revogar convite, listar membros e sair; e as mesmas rotas com UUID inexistente | 404 `EVENT_NOT_FOUND` em todos | AC-15 |
| AV-20 | As seis rotas desta feature sem `Authorization` | 401 | AC-15 |
| AV-21 | Ana (titular, com Bia) chama `DELETE /users/me`; sai do evento e repete | 409 `ACCOUNT_OWNS_EVENTS`; depois 204 e Bia titular | AC-16 |
| AV-22 | Bia (não titular) chama `DELETE /users/me` | 204; o evento segue com Ana titular e única membro | AC-16 |
| AV-23 | Verificação de módulos | passa; `users` não depende de `events` | AC-17 |

## Mudança de contrato

- Antes: `events.md` tem os papéis `OWNER`, `ASSESSOR`, `COLLABORATOR` e `VENDOR` com hierarquia, convite por e-mail de conta existente, troca de papel e remoção de membro, transferência de titularidade como ação explícita sem rota definida e `CannotRemoveOwnerException`; `auth.md` §2 lista cinco papéis; `guests`, `budget`, `tasks` e `registry` exigem `ASSESSOR` ou `COLLABORATOR` em suas rotas; `notifications` prevê `CollaboratorInvitedEvent`; `users.md` §11 deixa a `UserPublicApi` para quando um módulo precisar.
- Depois: papel único `OWNER`, no máximo 2 membros; todo membro lê e altera; apagar o evento é só do titular (403 `NOT_EVENT_OWNER`); convite por link autenticado, com token opaco guardado como hash, validade de 7 dias e um convite pendente por evento (`event_invites`), com os códigos `INVITE_NOT_FOUND`, `ALREADY_MEMBER` e `EVENT_FULL`; saída do próprio evento com passagem automática da titularidade e 409 `LAST_MEMBER` para o membro único; exclusão de conta sem mudança (ADR-008); `auth.md` §2 fica com o casal (`OWNER`) e o acesso por link público (`GUEST`); as rotas dos demais módulos passam a exigir "membro do evento"; sai o `CollaboratorInvitedEvent`; `UserPublicApi` com nome e avatar em lote.
- Motivo: o MVP atende o casal e os convidados; papéis intermediários aumentam a autorização sem uso real. O convite por link com aceite evita dar acesso total por e-mail digitado errado e não revela se um e-mail tem conta. Restringir a exclusão ao titular protege a única ação irreversível.

Aprovação pendente

## Questões em aberto

- Nenhuma.

## Plano

1. ADR do papel único no MVP; commit `docs(spec):` com `events`, `auth`, `users`, `guests`, `budget`, `tasks`, `registry`, `notifications` e `DOCUMENTACAO.md` (feature events-members); a feature passa a `pronta`.
2. Migração: `CHECK` em `role`, `invited_at` → `joined_at`, tabela `event_invites`.
3. `EventRole` com `OWNER`, autorização por participação e por titularidade; `auth` `Role` reduzido.
4. `UserPublicApi` no `users`; convites, membros e saída no `events`.
5. Testes com tags; retaguear ou remover os testes do `events-core` revogados.
6. Suíte completa no contêiner Maven contra o Compose; registro de entrega.

## Retomada

- Branch: main
- Último commit: f1b6648 docs: register events-core delivery
- AC verdes (comando e resultado): nenhum
- Arquivos não commitados: esta feature e o link no status
- Próxima ação: aprovação do contrato
- Bloqueio: aprovação da mudança de contrato

## Evidências

- Data: AAAA-MM-DD
- Comando: `mvn -f apps/api/pom.xml test`
- Resultado: Tests run: <N maior que zero>, Failures: <n>, Errors: <n>
- Commit ou PR verificado: <sha ou PR>
- Migrações criadas: <arquivos ou nenhuma>
- Cenários `manual:` executados (desta feature e os não revogados de delivered/): <resultado ou não há>

| Critério | Resultado | Prova |
|---|---|---|
| AC-01 | <resultado> | <tag> |
