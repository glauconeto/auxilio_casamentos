# ADR-002 — Monorepo

**Data**: 2026-11-27
**Status**: Aceito

---

## Contexto

O projeto tem dois artefatos principais: a API (Spring Boot) e o front-end (React). No futuro pode ter um app mobile (Expo). A questão é se esses artefatos vivem no mesmo repositório ou em repositórios separados.

As opções consideradas foram:

1. **Monorepo** — API, web e (futuramente) mobile no mesmo repositório.
2. **Repos separados** — um repositório por artefato.

## Decisão

Adotar **monorepo**.

## Motivação

- O back-end é um monólito modular — não há separação de deploy por domínio que justifique repos distintos.
- Tipos e contratos compartilhados entre front-end e back-end (gerados via OpenAPI) ficam em `packages/shared`, acessível a todos os artefatos sem publicação de pacote npm ou Maven.
- Um único `git log` mostra a evolução completa do produto. Mudanças que afetam API e front ao mesmo tempo ficam num único commit ou PR.
- Repos separados só se justificam quando times distintos trabalham em artefatos com ciclos de release independentes — não é o caso aqui.

## Consequências

- Estrutura de diretórios: `apps/api`, `apps/web`, futuramente `apps/mobile`, com `packages/shared` para código compartilhado.
- CI/CD usa path filters para rodar apenas o pipeline do artefato que mudou (evitar rebuild desnecessário da API quando só o front mudou).
- `.gitignore` cobre artefatos de build de todos os contextos (`target/`, `dist/`, `node_modules/`).
