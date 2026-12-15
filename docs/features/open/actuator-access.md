# Feature: Actuator fechado na porta pública

> Estado: em andamento
> Tipo: correção
> Módulos: auth

## Problema e escopo

Fora o healthcheck, as rotas do Actuator caíam na regra geral de "qualquer rota exige Bearer". Assim, qualquer conta registrada lia as métricas internas em `/actuator/prometheus` e `/actuator/info`, e `/actuator/health` mostrava detalhes de banco e de disco a quem apresentasse um token.

### Incluído

- `/actuator/health` anônimo, só com o estado agregado, para qualquer chamador.
- Demais rotas do Actuator negadas a todos na porta da API.

### Fora

- Modelo de acesso do Prometheus às métricas (feature de observabilidade).
- Mudança na lista de endpoints que o Actuator expõe.
- Porta de gestão separada.

## Referências

- Spec: [auth.md](../../specs/auth.md) §7
- ADR: Nenhum

## Critérios de aceite

- **AC-01** — `GET /actuator/health` responde 200 com `status` igual a `UP` e sem o campo `components`, tanto sem token quanto com access token válido.
- **AC-02** — Sem token, `GET` em `/actuator`, `/actuator/info`, `/actuator/prometheus` e `/actuator/health/db` responde 401 `UNAUTHORIZED`.
- **AC-03** — Com access token válido, `GET` em `/actuator`, `/actuator/info`, `/actuator/prometheus` e `/actuator/health/db` responde 403 `FORBIDDEN` no envelope de erro, com a mensagem `Acesso negado`.
- **AC-04** — Fechar o Actuator não muda o acesso às rotas da API: uma rota protegida sob `/api/v1` com access token válido continua respondendo 200.

## Cenários

| ID | Ação | Resultado esperado | AC |
|---|---|---|---|
| AV-01 | `GET /actuator/health` sem token e com token válido | 200 com `UP`, sem `components`, nos dois casos | AC-01 |
| AV-02 | `GET` sem token nas quatro rotas fechadas | 401 `UNAUTHORIZED` em todas | AC-02 |
| AV-03 | `GET` com token válido nas quatro rotas fechadas | 403 `FORBIDDEN` com `Acesso negado` em todas | AC-03 |
| AV-04 | `GET` em uma rota protegida de `/api/v1` com token válido | 200 | AC-04 |

## Mudança de contrato

- Antes: `auth.md` §7 só tratava `/actuator/health` como público; as demais rotas do Actuator seguiam a regra geral e eram servidas a qualquer conta autenticada, e o health mostrava detalhes a quem tivesse token.
- Depois: `/actuator/health` responde só o estado agregado, a qualquer chamador; as demais rotas do Actuator não são servidas a ninguém pela porta da API (401 sem token, 403 com token).
- Motivo: métricas e detalhes de infraestrutura não devem ficar ao alcance de qualquer conta registrada.

Aprovado pelo responsável pelo projeto em 2026-12-14

## Questões em aberto

- Nenhuma.

## Plano

1. Commitar a spec (`docs(spec): ... (feature actuator-access)`).
2. Negar `/actuator/**` na cadeia de segurança, mantendo o health anônimo, e desligar os detalhes do health.
3. Rodar a suíte completa e conferir na stack completa; entregar.

## Retomada

- Branch: `fix/security-hardening`
- Último commit: `fix(auth): deny the Actuator ... (feature actuator-access)`
- AC verdes (comando e resultado): AC-01 a AC-04 com `mvn -f apps/api/pom.xml test -Dtest=ActuatorAccessIT` (4 testes, sem falhas)
- Arquivos não commitados: nenhum
- Próxima ação: suíte completa e stack completa de pé; preencher Evidências e entregar
- Bloqueio: nenhum

## Evidências

- Data: AAAA-MM-DD
- Comando: `mvn -f apps/api/pom.xml test`
- Resultado: Tests run: <N maior que zero>, Failures: <n>, Errors: <n>
- Commit ou PR verificado: <sha ou PR>
- Migrações criadas: nenhuma
- Cenários `manual:` executados (desta feature e os não revogados de delivered/): <resultado>

| Critério | Resultado | Prova |
|---|---|---|
| AC-01 | <resultado> | <tag ou verificação manual> |
