# ADR-005 — Autenticação própria com Spring Security + JWT

**Data**: 2026-12-01
**Status**: Aceito

---

## Contexto

O sistema precisa autenticar usuários (casal, assessores, colaboradores) e autorizar ações por papel dentro de cada evento. A questão é implementar isso internamente ou delegar a um serviço externo.

As opções consideradas foram:

1. **Serviço externo** (Auth0, Clerk, Firebase Auth) — autenticação gerenciada externamente, integração via OAuth2/OIDC.
2. **Auth próprio** com Spring Security + JWT access token + refresh token opaco.

## Decisão

Adotar **autenticação própria** com Spring Security.

## Motivação

- **Controle total sobre RBAC**: o sistema tem papéis por evento (um usuário é `OWNER` num evento e `COLLABORATOR` em outro). Serviços externos têm modelos de autorização genéricos que não se encaixam bem nessa estrutura sem customização significativa.
- **Sem custo por usuário**: serviços como Auth0 e Clerk cobram por MAU (monthly active user) acima do free tier — inviável no longo prazo sem receita garantida.
- **LGPD**: dados de autenticação ficam no banco próprio, sob controle total. Não há dependência de provedor externo para exclusão de dados (direito do titular).
- **Simplicidade operacional**: Spring Security já está na stack; adicionar um serviço externo introduz um ponto de falha e latência externa no login.
- A implementação é bem compreendida e spec'd em `docs/specs/auth.md`.

## Consequências

- **Access token**: JWT (HS256), TTL 15 minutos. Payload: `sub` (userId), `iat`, `exp`.
- **Refresh token**: string opaca (32 bytes hex via `SecureRandom`). Armazenado como hash SHA-256 na tabela `auth_refresh_tokens`. TTL 7 dias, rotacionado a cada uso.
- **Senhas**: BCrypt com `strength = 12`.
- **RBAC**: papel verificado no contexto do evento via `EventAuthorizationService`, não no token JWT (evita tokens grandes e stale).
- Mudança futura para OAuth2/OIDC (ex.: "Login com Google") pode ser adicionada sem substituir o sistema atual — Spring Security suporta múltiplos providers.

## Nota de correção (2026-12-03)

- A tabela dos refresh tokens é `refresh_tokens`, e não `auth_refresh_tokens` como citado em "Consequências".
- O refresh token é persistido no PostgreSQL (apenas o hash SHA-256), não no Redis.

A decisão registrada neste ADR não muda.
