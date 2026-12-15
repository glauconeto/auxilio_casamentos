# Auxílio ao Casamento

Aplicação de auxílio à organização de casamentos (dashboard, lista de desejos, convidados, evento, orçamento).

## Documentação

- [Estado do projeto](docs/status.md) — ponto de entrada para andamento e próximos passos.
- [DOCUMENTACAO.md](docs/DOCUMENTACAO.md) — produto: visão, requisitos, fluxos, privacidade e roadmap.
- [docs/specs/](docs/specs/) — especificação por módulo · [docs/adr/](docs/adr/) — decisões de arquitetura.
- [Fluxo do second brain](docs/guides/second-brain.md) · [guia de testes](docs/guides/testing.md).
- [AGENTS.md](AGENTS.md) — convenções do repositório.
- [infra/compose/README.md](infra/compose/README.md) — ambiente Docker local.

## Stack

- Back-end: Spring Boot 3 + Spring Modulith (Java), PostgreSQL, Redis, Flyway.
- Front-end: React 18 + Vite + Zustand + Tailwind + shadcn/ui + Framer Motion.

## Como rodar

```bash
# 1. Stack local completa (uma vez: copie as credenciais de dev e gere o segredo do JWT)
cp infra/compose/.env.example infra/compose/.env
sed -i "s|^JWT_SECRET=.*|JWT_SECRET=$(openssl rand -hex 32)|" infra/compose/.env
docker compose -f infra/compose/docker-compose.yml up -d --build

# 2. Testes (unitários + integração — os de integração usam Postgres e Redis do Compose)
mvn -f apps/api/pom.xml test

# 3. Testes + lint de formatação (o mesmo que o CI roda); para corrigir a formatação:
mvn -f apps/api/pom.xml verify
mvn -f apps/api/pom.xml spotless:apply

# API em http://localhost:8080
# Swagger: http://localhost:8080/swagger-ui.html (condições de acesso em docs/specs/api.md §12)
```

O CI (GitHub Actions, `.github/workflows/ci.yml`) roda em todo push na `main` e em PRs: verificação da documentação, `shellcheck`, `mvn verify` contra o Compose e build da imagem.
