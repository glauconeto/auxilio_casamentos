# ADR-007 — Principal autenticado no módulo `shared`

**Data**: 2026-12-03
**Status**: Aceito

---

## Contexto

Os módulos de negócio precisam saber quem é o usuário autenticado. O principal de segurança, `AuthenticatedUser`, foi declarado em `auth/api`. O `auth`, porém, já depende do `users` para ler credenciais. Se o `users` importar `AuthenticatedUser` do `auth`, surge o ciclo `auth -> users -> auth`, e o `ApplicationModules.verify()` reprova o build. O ciclo foi confirmado por execução, em uma cópia do back-end.

As opções consideradas foram:

1. **Mover `AuthenticatedUser` para o `shared`**.
2. **Ler o identificador por expressão no `users`** (`@AuthenticationPrincipal(expression = ...)`), sem importar o tipo do `auth`.
3. **Inverter a dependência**: levar para o `auth` a API de credenciais e o evento de registro, fazendo o `users` depender do `auth`.

## Decisão

- `AuthenticatedUser` pertence ao módulo `shared`.
- O módulo `users` **não depende** do módulo `auth`.

## Motivação

- Resolve o ciclo mantendo a verificação de tipos pelo compilador, para o `users` e para os módulos futuros.
- A expressão deixaria o acoplamento ao `auth` escondido em uma string, sem checagem de tipo e fora do alcance do Spring Modulith.
- Inverter a dependência exigiria mover vários tipos e refazer o fluxo de registro.

## Consequências

- O `shared`, antes só de utilitários, passa a guardar também o principal de segurança.
- O `auth` continua responsável por autenticar: é o filtro JWT dele que preenche o principal.
- Os demais módulos obtêm o usuário autenticado pelo `shared`, sem depender do `auth`.
- O papel (RBAC) continua fora do principal.
