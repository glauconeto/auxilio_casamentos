# Feature: CI e lint do repositório

> Estado: entregue em 2026-12-09
> Tipo: feature
> Módulos: infra

## Problema e escopo

A suíte da API, a verificação da documentação e a formatação do código dependem de quem lembra de rodá-las à mão (divergência `sem-ci` do status). O resultado esperado é que todo push na `main` e todo PR para a `main` executem automaticamente a suíte completa contra o Compose, `scripts/check-docs.sh`, o lint do Java e dos scripts e o build da imagem da API, e que qualquer falha reprove a execução.

### Incluído

- Workflow do GitHub Actions disparado por push na `main` e por PR para a `main`.
- Formatação do Java verificada pelo Spotless (palantir-java-format) em `mvn verify`, com `mvn spotless:apply` para corrigir; formatação inicial do código existente em commit próprio, sem efeito observável.
- `shellcheck` nos scripts de `scripts/`.
- Build da imagem Docker da API.
- Comandos de lint em `AGENTS.md`, no guia de testes e no `README`.

### Fora

- Front-end (`apps/web` não existe): lint e testes dele entram com o próprio app.
- Proteção da branch `main` (checks obrigatórios), que é configuração do repositório no GitHub.
- Publicação de imagem, deploy e análise de cobertura.
- Regras de análise estática além da formatação (Checkstyle, SpotBugs, `-Werror`).

## Referências

- Produto: [DOCUMENTACAO.md](../../DOCUMENTACAO.md) §14, Fase 0
- Convenções: [AGENTS.md](../../../AGENTS.md) §4, §5 e §8; [guia de testes](../../guides/testing.md); [fluxo do second brain](../../guides/second-brain.md) §14
- ADR: Nenhum

## Critérios de aceite

- **AC-01** — O workflow `CI` roda em todo push na `main` e em todo PR com base `main`, e uma nova execução no mesmo PR cancela a anterior ainda em curso. manual: conferir na aba Actions as execuções do PR desta feature e do push do merge; o disparo pelo GitHub não é alcançável pela suíte JUnit.
- **AC-02** — O job `docs` executa `scripts/check-docs.sh` com o histórico completo, usando como base o merge-base com a `main` no PR e o commit anterior ao push na `main`; saída diferente de 0 reprova a execução. manual: ver o log do job no PR desta feature e, em um commit descartável, quebrar uma regra do script e ver o job falhar; o comportamento depende do runner.
- **AC-03** — O job `api` sobe `postgres` e `redis` pelo `infra/compose/docker-compose.yml` com o `.env` copiado de `.env.example`, executa `mvn -B verify` (suíte completa, `*Test` e `*IT`) e reprova a execução se algum teste falhar; os relatórios do Surefire ficam como artefato da execução. manual: conferir no log do job o `Tests run:` maior que zero e o artefato; o ambiente é o do runner.
- **AC-04** — `mvn verify` falha quando um arquivo Java em `apps/api/src` não segue a formatação do palantir-java-format ou tem import não usado, apontando o arquivo; `mvn spotless:apply` corrige e o `verify` volta a passar. manual: desformatar um arquivo localmente, rodar `mvn verify` em contêiner, aplicar `spotless:apply` e rodar de novo; é verificação de build, não de comportamento da aplicação.
- **AC-05** — O job `lint-scripts` executa `shellcheck` em `scripts/*.sh` e reprova a execução com qualquer achado. manual: conferir o log do job no PR desta feature e rodar `shellcheck` localmente em contêiner; é verificação de build.
- **AC-06** — O job `docker` constrói a imagem de `apps/api/Dockerfile` e reprova a execução se o build falhar. manual: conferir o log do job no PR desta feature; é verificação de build.

## Cenários

| ID | Ação | Resultado esperado | AC |
|---|---|---|---|
| AV-01 | manual: abrir o PR desta feature e depois enviar outro commit a ele (disparo e cancelamento só se observam no GitHub) | Uma execução de `CI` por commit; a anterior, se em curso, aparece cancelada | AC-01 |
| AV-02 | manual: após o merge, abrir a execução do push na `main` (só se observa no GitHub) | Execução de `CI` para o commit de merge, com os quatro jobs | AC-01, AC-02 |
| AV-03 | manual: no PR, abrir o log do job `docs` (só se observa no runner) | `check-docs.sh` executado com a base do merge-base; saída 0 | AC-02 |
| AV-04 | manual: em uma branch descartável, mover um arquivo de `docs/features/delivered/` e abrir PR (falha proposital só se observa no runner) | Job `docs` reprovado com a falha 2 do script | AC-02 |
| AV-05 | manual: no PR, abrir o log e os artefatos do job `api` (ambiente do runner) | `Tests run:` maior que zero, sem falhas; artefato com os relatórios do Surefire | AC-03 |
| AV-06 | manual: desformatar um arquivo Java e rodar `mvn -B verify` em contêiner; depois `mvn spotless:apply` e `verify` de novo (verificação de build) | Primeiro `verify` falha citando o arquivo; o segundo passa | AC-04 |
| AV-07 | manual: no PR, abrir o log do job `lint-scripts`; localmente, rodar `shellcheck scripts/*.sh` em contêiner (verificação de build) | Nenhum achado; saída 0 | AC-05 |
| AV-08 | manual: no PR, abrir o log do job `docker` (verificação de build) | Imagem construída com sucesso | AC-06 |

## Mudança de contrato

Nenhuma.

## Questões em aberto

Nenhuma.

## Plano

1. Spotless no `pom.xml` (palantir-java-format e remoção de imports não usados), com `check` na fase `verify`.
2. Formatar o código existente com `spotless:apply` em um commit `refactor:` separado; rodar a suíte completa em contêiner.
3. Ajustar `scripts/check-docs.sh` aos achados do `shellcheck`, se houver.
4. Criar `.github/workflows/ci.yml` com os jobs `docs`, `lint-scripts`, `api` e `docker`.
5. Atualizar `AGENTS.md`, o guia de testes, o fluxo do second brain (§14) e o `README` com os comandos e o CI.
6. Abrir o PR, conferir as execuções e os cenários manuais; entregar após o merge.

## Evidências

- Data: 2026-12-09
- Comando: `mvn -B -f apps/api/pom.xml verify` no job `api` do CI (Postgres e Redis do Compose no runner); localmente, `mvn -B verify` no contêiner `maven:3.9-eclipse-temurin-21` com `--network host`, contra o Compose
- Resultado: Tests run: 175, Failures: 0, Errors: 0, Skipped: 0; `spotless:check` sem violações; BUILD SUCCESS (no CI, no run 48434914259 do push na `main`; localmente, na árvore igual ao commit `7c9f26d`)
- Commit ou PR verificado: PR #1, merge `97e94df` na `main`; run 48434914259 (push na `main`), os quatro jobs `success`
- Migrações criadas: nenhuma
- Cenários `manual:` executados: os oito desta feature, abaixo. Os cenários manuais dos registros em `delivered/` não foram reexecutados: esta entrega não altera código da aplicação além do `Clock` injetado no `RateLimiter`, coberto pela suíte, e da formatação.

| Critério | Resultado | Prova |
|---|---|---|
| AC-01 | ok | manual: AV-01, no PR descartável #2 (fechado sem merge), o run 48433917360 foi cancelado pelo push seguinte; AV-02, o run 48434914259 rodou no push do merge `97e94df` na `main`, com os quatro jobs |
| AC-02 | ok | manual: AV-03, `check-docs: base e8bf87f; 0 falha(s)` no PR #1 (run 48433253629) e no push na `main` (run 48434914259, base = commit anterior ao push); AV-04, o run 48433982520 do PR #2 reprovou só o job `docs` com `FALHA [2] ... registro entregue removido ou renomeado` |
| AC-03 | ok | manual: AV-05, job `api` com `Tests run: 175, Failures: 0, Errors: 0, Skipped: 0` nos runs 48433253629 e 48434914259; artefato `surefire-reports` publicado |
| AC-04 | ok | manual: AV-06, em contêiner, `ClockConfig.java` desformatado deu `mvn -B -DskipTests verify` com BUILD FAILURE citando o arquivo; depois de `mvn spotless:apply`, BUILD SUCCESS |
| AC-05 | ok | manual: AV-07, job `lint-scripts` `success` nos runs 48433253629 e 48434914259; localmente, `koalaman/shellcheck:stable scripts/*.sh` com saída 0 |
| AC-06 | ok | manual: AV-08, job `docker` `success` nos runs 48433253629 e 48434914259 |
