# Estado do projeto

Porta de entrada para o trabalho. As regras de uso e atualização estão no [fluxo do second brain](guides/second-brain.md).

## Agora

1. [shared-authenticated-user](features/open/shared-authenticated-user.md)
2. [users-profile](features/open/users-profile.md)
3. [auth-inactive-account](features/open/auth-inactive-account.md)
4. [api-docs-exposure](features/open/api-docs-exposure.md)
5. [auth-public-routes](features/open/auth-public-routes.md)

## Áreas

[Roadmap](DOCUMENTACAO.md): a Fase 0 está em andamento.

| Área | Código | Spec |
|---|---|---|
| `shared` | parcial | [shared](specs/shared.md) |
| `auth` | parcial | [auth](specs/auth.md) |
| `users` | parcial | [users](specs/users.md) |
| Convenções da API | parcial | [api](specs/api.md) |
| `events` (há só uma tabela inicial) | ausente | [events](specs/events.md) |
| `guests`, `registry` | ausente | [guests](specs/guests.md), [registry](specs/registry.md) |
| `vendors`, `budget`, `tasks` | ausente | [vendors](specs/vendors.md), [budget](specs/budget.md), [tasks](specs/tasks.md) |
| `notifications` | ausente | [notifications](specs/notifications.md) |
| Front-end web | ausente | [frontend](specs/frontend.md) |

## Em aberto

- [api-docs-exposure](features/open/api-docs-exposure.md)
- [auth-inactive-account](features/open/auth-inactive-account.md)
- [auth-public-routes](features/open/auth-public-routes.md)
- [shared-authenticated-user](features/open/shared-authenticated-user.md)
- [users-profile](features/open/users-profile.md)

## Divergências e dívidas conhecidas

| ID | Código faz / spec diz (ou "sem teste") | Fonte | Resolvida por |
|---|---|---|---|
| principal-no-auth | `AuthenticatedUser` está em `auth/api`; a spec o põe no `shared` | shared §13 | shared-authenticated-user |
| perfil-ausente | Sem GET/PATCH `/users/me` nem coluna `avatar_url`; `UserResponse` sem `avatarUrl` e `createdAt`; sem `UserServiceTest` e `UserControllerIT` | users §2-4, §10 | users-profile |
| cadastro-trim | Cadastro valida o nome antes de aparar: `" a "` grava 1 caractere | auth §4 | users-profile |
| conta-inativa | Refresh e `/auth/me` não verificam o status da conta | auth §6 | auth-inactive-account |
| openapi-exposicao | Swagger e `/v3/api-docs` exigem Bearer; `SPRINGDOC_ENABLED`, citada no README, não é lida | api §12 | api-docs-exposure |
| rotas-publicas | Libera todo método em `/rsvp/**` e `/api/v1/registry/public/**`, e `/registry/*/reserve`; `/api/v1/rsvp` exige Bearer; `SecurityConfigIT` fixa o antigo | auth §7 | auth-public-routes |
| conta-exclusao | Sem `DELETE /users/me`, porta de titularidade, `CannotDeleteLastOwnerException` e `UserDeletedEvent` | users §4, §7; ADR-008 | feature de exclusão de conta |
| exclusao-decisoes | Indefinido: conferir a senha sem `users` depender de `auth` (e o código do 401); nome e dono de `CANNOT_DELETE_LAST_OWNER`; corrida com a FK vira 409? | users §4, §9; api §6 | feature de exclusão de conta |
| perfil-terceiros | Sem `GET /users/:id`; `UserNotFoundException` não estende `ApiException` (daria 500) e um construtor põe o e-mail na mensagem | users §4, §9 | feature de `/users/:id` |
| users-revalidar-status | `status` e `emailVerified` ficam no `UserResponse`, a revalidar depois que o módulo `users` for finalizado | users §3 | revisão final de `users` |
| users-status-deleted | Valor `DELETED` perde utilidade com a remoção real e não foi removido | ADR-008 | revisão final de `users` |
| schema-events | Tabela `events` sem `description` e com `owner_id` em `CASCADE`; a spec pede o campo e `RESTRICT` | events §2; ADR-008 | primeira feature de `events` |
| modulos-ciclo | `events` consome APIs de módulos que dependem dele: ciclo provável (inferido das specs) | events §5; vendors §6 | primeira feature de `events` |
| events-posse | Indefinido: rota e regras da transferência de titularidade; remover ou rebaixar `OWNER` não titular; erro ao rebaixar o titular | events §4, §5 | primeira feature de `events` |
| events-lista-exclusao | Indefinido: ordenação padrão de `GET /events`; `EventDeletedEvent` tratado antes do `DELETE` ou com dados, e o rollback | events §4, §7 | primeira feature de `events` |
| eventos-nao-declarados | `notifications` espera `CollaboratorInvitedEvent` e `BudgetAlertEvent`, que `events` e `budget` não declaram | notifications §4 | primeira feature de `notifications` |
| welcome-segredo | `UserRegisteredEvent` carrega `passwordHash`: o `WELCOME` exige listener síncrono ou evento sem segredo | shared §12; notifications §4 | primeira feature de `notifications` |
| anonimizacao | Indefinido: valor anonimizado; registros sem `recipient_id`; PII em `subject` e `last_error`; e-mails retidos ao excluir evento | notifications §3, §4 | primeira feature de `notifications` |
| whatsapp-fase | RF12 põe e-mail e WhatsApp na fase 2; a Fase 2 do roadmap cita só e-mail | DOCUMENTACAO §4, §14 | primeira feature de `notifications` |
| registry-reserva | §1 diz não revelar quem reservou; §5 mostra o nome ao casal; `reveal_at` nulo aparece como "nunca" | registry §1, §2, §5 | primeira feature de `registry` |
| registry-publico | Indefinido: filtros e ordenação da lista pública; `imageUrl` externa ou no storage | registry §2, §4 | primeira feature de `registry` |
| vendors-arquivos | Indefinido: quando apagar arquivos, falha do storage, exclusão ou troca isolada de `fileUrl` | vendors §5, §6 | primeira feature de `vendors` |
| budget-cancelada | Cita despesas canceladas, mas `ExpenseStatus` não tem esse valor | budget §5 | primeira feature de `budget` |
| tasks-membro-ativo | "Membro ativo do evento" não é definido | tasks §5 | primeira feature de `tasks` |
| paginacao | Sem `PageResponse`, `PageMeta` e `MAX_PAGE_SIZE_EXCEEDED`; sem teste | api §4; shared §3 | primeira listagem paginada |
| rastreio-logs | Sem filtro de requisição, MDC, log JSON e `X-Request-Id` gerado; `X-Event-Id` não tratado e fora do CORS; sem teste | shared §5; api §9, §10 | feature de observabilidade |
| pii-masker | Sem `PiiMasker`; sem teste | shared §7 | primeira feature que registrar PII |
| storage | Sem `StorageService` nem emulador S3; fluxo de upload, implementação local e provedor indefinidos | shared §4 | primeira feature com arquivos |
| erros-sem-teste | Sem teste de `ConstraintViolationException`, `AccessDeniedException` e `AuthenticationException` | shared §11 | próxima feature de `shared` |
| erros-framework | `Content-Type` não suportado responde 500 `INTERNAL_ERROR`; a spec não define o status | shared §2; api §5 | a definir |
| rate-limit-global | Limite de 300 req/min por usuário autenticado não implementado | api §8 | a definir |
| rate-limit-proxy | IP vem de `X-Forwarded-For` ou `X-Real-IP` sem lista de proxies confiáveis | auth §5 | decidir antes de expor a API |
| event-publication | Retenção e limpeza da tabela indefinidas | shared §12 | primeiro listener persistido |
| auth-sem-teste | Sem teste: 403 da cadeia de filtros; precedência do IP; gravação do IP e do `User-Agent` (truncado) no refresh token; filtro JWT seguir a cadeia sem `Authorization` ou com `Basic`; duração configurada dos tokens (15 min e 7 dias), HS256 e custo 12 do BCrypt | auth §3, §5 a §7 | próxima feature de `auth` |
| auth-sem-teste-http | Sem teste: 422 de login, refresh e logout; limites da senha; logout de token desconhecido; `/auth/me` de conta inexistente por HTTP; `CORS_ALLOWED_ORIGINS`, métodos e headers do CORS | auth §4, §5; api §9 | próxima feature de `auth` |
| cadastro-sem-teste | Sem teste contra o banco: corrida de e-mail (só simulada), propagação da falha do listener ao publicador, atomicidade do registro e cascata dos refresh tokens | auth §3, §5; users §5 | próxima feature de `auth` |
| email-trim-http | E-mail com espaços nas pontas responde 422 (confirmado no login da API local); a spec manda aparar antes de consultar | auth §5, §6 | `fix:` na próxima feature de `auth` |
| ip-longo | IP vindo de header não é cortado e a coluna aceita 64 caracteres: valor maior deve causar 500 (inferido do código) | auth §3, §5 | decidir cortar ou recusar; próxima feature de `auth` |
| teste-rate-limit | `AuthControllerIT` usa a janela de 60 s: os testes de limite podem falhar na virada da janela | `AuthControllerIT` | correção direta |
| openapi-anotacoes | DTOs sem `@Schema`; 429 do registro sem `@ApiResponse` | api §12 | próxima feature de `auth` |
| prototipo-ux | Prototipar o dashboard e o fluxo de RSVP para validar a experiência | DOCUMENTACAO §14 | antes do front-end |
| jwt-segredo-minimo | O código recusa segredo do JWT com menos de 32 bytes (há teste); nenhuma spec define o mínimo | auth §6 | a definir |
| jwt-displayname | `@DisplayName` diz "15 minutos (600 s)"; 15 minutos são 900 s | `JwtServiceTest` | correção direta |
| sem-ci | Não há CI nem lint: suíte e `check-docs.sh` são manuais; criação de evento (Fase 0) ausente | DOCUMENTACAO §14 | features da Fase 0 |
| infra-futura | Provedor de cloud, de object storage e CDN indefinidos | DOCUMENTACAO §13, §17 | antes de sair do servidor doméstico |
| residuos | `docs/arquitetura.png` mostra Vue 3 e worker separado, contra ADR-001 e ADR-003; comentário de andamento no `docker-compose.yml` | os próprios arquivos | limpeza direta |

## Entradas

- [Fluxo do second brain](guides/second-brain.md) e [guia de testes](guides/testing.md)
- [Specs](specs/) e [ADRs](adr/)
- [Documentação de produto](DOCUMENTACAO.md)
- [Entregas](features/delivered/): o diretório é o índice
