# Feature: Segredo do JWT obrigatório e sem valor padrão

> Estado: entregue em 2026-12-14
> Tipo: correção
> Módulos: auth

## Problema e escopo

O segredo que assina os access tokens tinha um valor padrão no `application.yml`, repetido no `.env.example`. Como o valor é público, quem subisse a API sem definir `JWT_SECRET`, ou com o `.env` copiado do exemplo, aceitava tokens forjados por qualquer pessoa: com ele foi possível assinar um token e ler `GET /users/me` de outra conta.

### Incluído

- `app.jwt.secret` sem valor padrão: a API não sobe sem `JWT_SECRET`.
- Recusa do valor de exemplo que já foi público.
- Mínimo de 32 bytes passa a constar da spec.
- `.env.example` com `JWT_SECRET` vazio, segredo próprio na suíte de testes e geração do segredo no CI e nas instruções de execução.

### Fora

- Rotação do segredo e invalidação dos tokens já emitidos.
- Troca do algoritmo de assinatura ou do payload do token.
- Demais valores padrão de desenvolvimento do `application.yml` (banco, Redis, CORS).

## Referências

- Spec: [auth.md](../../specs/auth.md) §6
- ADR: ADR-005

## Critérios de aceite

- **AC-01** — O `application.yml` da aplicação não define valor padrão para `app.jwt.secret`; sem `JWT_SECRET`, ou com ela em branco, a aplicação não sobe e o erro cita `JWT_SECRET`.
- **AC-02** — Com o segredo igual a `dev-only-jwt-secret-not-for-production-0123456789`, a aplicação não sobe, e a mensagem do erro não reproduz o segredo.
- **AC-03** — Com um segredo de menos de 32 bytes, a aplicação não sobe e o erro cita o mínimo de 32.
- **AC-04** — Com um segredo de 32 bytes, diferente do valor de exemplo, o serviço de JWT é criado e valida os access tokens que emite.
- **AC-05** — O `infra/compose/.env.example` traz `JWT_SECRET` vazio: com um `.env` copiado dele sem alteração, o Compose recusa o comando citando `JWT_SECRET`. manual: executar `env -u JWT_SECRET docker compose --env-file infra/compose/.env.example -f infra/compose/docker-compose.yml config` e conferir o erro; a interpolação do Compose não é alcançada pela suíte JUnit.

## Cenários

| ID | Ação | Resultado esperado | AC |
|---|---|---|---|
| AV-01 | Ler `app.jwt.secret` do `application.yml` da aplicação | Só o repasse de `JWT_SECRET`, com padrão vazio | AC-01 |
| AV-02 | Subir o serviço de JWT com o segredo vazio e com um só de espaços | O contexto falha, com `JWT_SECRET` na mensagem | AC-01 |
| AV-03 | Subir o serviço de JWT com o valor de exemplo | O contexto falha; a mensagem não contém o valor | AC-02 |
| AV-04 | Criar o serviço de JWT com um segredo de 31 bytes | Falha citando 32 | AC-03 |
| AV-05 | Criar o serviço de JWT com um segredo de 32 bytes e validar um token emitido por ele | O token é válido e devolve o `sub` | AC-04 |
| AV-06 | manual: rodar `config` do Compose com o `.env.example` sem alteração, pelo comando do AC-05 (o Compose fica fora da suíte JUnit) | Erro citando `JWT_SECRET` | AC-05 |

## Mudança de contrato

- Antes: `auth.md` §6 só definia o algoritmo e a duração do access token. O `application.yml` trazia um segredo padrão de desenvolvimento, e a spec não definia tamanho mínimo.
- Depois: o segredo vem de `JWT_SECRET`, sem valor padrão; a aplicação não sobe com ele ausente, em branco, com menos de 32 bytes ou igual ao valor de exemplo público.
- Motivo: o valor padrão é público e permitia forjar access tokens de qualquer conta.

Aprovado pelo responsável pelo projeto em 2026-12-14

## Questões em aberto

- Nenhuma.

## Plano

1. Commitar a spec (`docs(spec): ... (feature jwt-secret-required)`).
2. Remover o valor padrão, recusar o valor de exemplo e dar à suíte um segredo próprio.
3. Ajustar `.env.example`, Compose, CI e instruções de execução.
4. Rodar a suíte completa e o cenário manual; entregar.

## Evidências

- Data: 2026-12-14
- Comando: `DB_NAME=auxilio_sec_hardening mvn -B -f apps/api/pom.xml verify` (suíte completa e formatação), com `postgres` e `redis` do Compose de pé
- Resultado: Tests run: 275, Failures: 0, Errors: 0, Skipped: 0; BUILD SUCCESS
- Commit ou PR verificado: `9a4a0ec` (a mudança desta feature é o `98fb417`)
- Migrações criadas: nenhuma
- Cenários `manual:` executados (desta feature e os não revogados de delivered/): AV-06 desta feature, pelo comando do AC-05: `error while interpolating services.api.environment.JWT_SECRET: required variable JWT_SECRET is missing a value`, saída 1. `api-docs-exposure.AV-06` na stack completa reconstruída (serviço `api` do Compose, porta 18080, `.env` gerado do `.env.example` com segredo novo): `/v3/api-docs` → 200 com `SPRINGDOC_ENABLED=true` e 404 sem a variável. `ci-lint.AV-07` só na parte local (`shellcheck` em contêiner, saída 0) e `ci-lint.AV-08` só na construção local da imagem. Não executados: `ci-lint.AV-01` a `AV-05`, que dependem do GitHub Actions (a branch não foi enviada), e `AV-06`, coberto aqui apenas pela checagem de formatação do `verify`.
- Conferência adicional com a imagem construída: com `JWT_SECRET` igual ao valor de exemplo, o contêiner sai com código 1 e a mensagem `JWT_SECRET usa o valor de exemplo, que é público`, sem o valor no log; sem `JWT_SECRET`, sai com código 1 e `JWT_SECRET não definido`. Na stack de pé, um token assinado com o valor de exemplo responde 401 `UNAUTHORIZED` em `GET /api/v1/users/me`.
- O passo novo do CI foi simulado em uma cópia do `.env.example` (o `sed` grava 64 caracteres hexadecimais e o `config` do Compose lista os três serviços); o workflow alterado não foi executado no GitHub Actions.

| Critério | Resultado | Prova |
|---|---|---|
| AC-01 | Aprovado | `jwt-secret-required.AC-01` |
| AC-02 | Aprovado | `jwt-secret-required.AC-02` |
| AC-03 | Aprovado | `jwt-secret-required.AC-03` |
| AC-04 | Aprovado | `jwt-secret-required.AC-04` |
| AC-05 | Aprovado | cenário `manual:` AV-06 executado (erro do Compose citando `JWT_SECRET`) |
