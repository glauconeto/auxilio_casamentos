# Feature: principal autenticado no módulo shared

> Estado: entregue em 2026-12-03
> Tipo: feature
> Módulos: shared, auth, users

## Problema e escopo

O `users` precisa saber quem é o usuário autenticado, mas importar `AuthenticatedUser` do `auth` cria o ciclo `auth -> users -> auth`, que reprova a verificação de módulos. O resultado esperado é o principal disponível no `shared`, sem mudança no comportamento HTTP.

### Incluído

- Mover `AuthenticatedUser` de `auth` para `shared`, ajustando o código e os testes que o usam.
- Verificação automatizada de que o `users` não depende do `auth`.

### Fora

- Endpoints de perfil (feature `users-profile`).
- Mudanças no JWT, no filtro, nas rotas públicas ou nos erros.

## Referências

- Specs: [shared.md](../../specs/shared.md) §9 e §13; [auth.md](../../specs/auth.md) §8 e §11; [users.md](../../specs/users.md) §11
- ADR: [ADR-007](../../adr/ADR-007-principal-autenticado-no-shared.md)

## Critérios de aceite

- **AC-01** — O tipo `AuthenticatedUser` (record com `UUID id`, `current()` e `currentUserId()`) pertence ao módulo `shared`, no pacote `com.auxiliocasamento.shared.security`, e o módulo `auth` não declara tipo com esse nome.
- **AC-02** — Em uma requisição com access token válido, `AuthenticatedUser.currentUserId()` devolve o UUID do `sub` do token; sem usuário autenticado no contexto de segurança, `current()` e `currentUserId()` lançam `IllegalStateException`.
- **AC-03** — O comportamento HTTP da autenticação não muda: rota protegida sem token responde 401 `UNAUTHORIZED` com a mensagem `Autenticação necessária`; com token inválido ou expirado, 401 `UNAUTHORIZED` com a mensagem `Access token inválido ou expirado`; com token válido, a requisição é atendida sem criar sessão.
- **AC-04** — A verificação de módulos (`ApplicationModules.verify()`) passa e o módulo `users` não tem nenhuma dependência do módulo `auth`.

## Cenários

| ID | Ação | Resultado esperado | AC |
|---|---|---|---|
| AV-01 | Inspecionar onde o tipo do principal é declarado | Declarado em `com.auxiliocasamento.shared.security`; não existe tipo `AuthenticatedUser` sob o pacote do `auth` | AC-01 |
| AV-02 | Chamar uma rota protegida com access token válido do usuário X | 200 com o identificador X lido do principal; nenhuma sessão é criada | AC-02, AC-03 |
| AV-03 | Chamar `current()` e `currentUserId()` sem autenticação no contexto | `IllegalStateException` nos dois casos | AC-02 |
| AV-04 | Chamar uma rota protegida sem token | 401 `UNAUTHORIZED`, mensagem `Autenticação necessária` | AC-03 |
| AV-05 | Chamar uma rota protegida com um token malformado e com um token expirado | 401 `UNAUTHORIZED`, mensagem `Access token inválido ou expirado`, nos dois casos | AC-03 |
| AV-06 | Executar a verificação de módulos e listar as dependências do módulo `users` | A verificação passa; nenhuma dependência aponta para o `auth` | AC-04 |

## Mudança de contrato

- Antes: `auth.md` declarava `AuthenticatedUser` em `auth/api`, como interface pública do `auth` consumida pelos outros módulos.
- Depois: o tipo pertence ao `shared` (`shared.md` §13); o `auth` o preenche pelo filtro JWT e o `users` não depende do `auth`.
- Motivo: o uso pelo `users` criaria um ciclo entre módulos (ADR-007).

Aprovado pelo responsável pelo projeto em 2026-12-03

## Questões em aberto

- Nenhuma.

## Plano

1. Criar `AuthenticatedUser` em `shared/security` e remover o de `auth/api`.
2. Ajustar os imports e o Javadoc no `auth` (`AuthController`, `JwtAuthenticationFilter`, `package-info.java` de `auth/api`).
3. Ajustar os testes existentes que importam o tipo: `JwtAuthenticationFilterTest` e `WhoamiTestController`.
4. Acrescentar o teste unitário do principal, o caso de token expirado em `SecurityConfigIT` e, junto do `ApplicationModulesTest`, a verificação das dependências do `users`; aplicar as tags.
5. Executar a suíte completa.

## Evidências

- Data: 2026-12-03
- Ambiente: `postgres`, `redis` e `rabbitmq` do Compose de pé; Java 21.0.13.1 e Maven 3.9.10
- Comando: `mvn -f apps/api/pom.xml test`
- Resultado: Tests run: 71, Failures: 0, Errors: 0, Skipped: 0 (BUILD SUCCESS)
- Commit ou PR verificado: `d83f0bab5786c414aa56458f54bf508ef940135f` (`feat(shared): move AuthenticatedUser principal to shared/security (feature shared-authenticated-user)`), branch `main`, árvore de trabalho limpa após o commit
- Filtro por critério: `mvn -f apps/api/pom.xml test -Dgroups='shared-authenticated-user.AC-01|shared-authenticated-user.AC-02|shared-authenticated-user.AC-03|shared-authenticated-user.AC-04|shared-authenticated-user.AV-01|shared-authenticated-user.AV-02|shared-authenticated-user.AV-03|shared-authenticated-user.AV-04|shared-authenticated-user.AV-05|shared-authenticated-user.AV-06'` no mesmo commit: Tests run: 8, Failures: 0, Errors: 0, Skipped: 0
- Migrações criadas: nenhuma
- Cenários `manual:` executados (desta feature e os não revogados de delivered/): não há (nenhum registro entregue declara `manual:`)

"Aprovado" abaixo significa que todos os testes com a tag do critério passaram na execução da suíte completa.

| Critério | Resultado | Prova |
|---|---|---|
| AC-01 | Aprovado | `shared-authenticated-user.AC-01`, 1 teste (`AuthenticatedUserTest`) |
| AC-02 | Aprovado | `shared-authenticated-user.AC-02`, 3 testes (`AuthenticatedUserTest`, `SecurityConfigIT`) |
| AC-03 | Aprovado | `shared-authenticated-user.AC-03`, 4 testes (`SecurityConfigIT`) |
| AC-04 | Aprovado | `shared-authenticated-user.AC-04`, 1 teste (`ApplicationModulesTest`) |
