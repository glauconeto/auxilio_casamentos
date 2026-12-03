# Auxílio ao Casamento

Aplicação de auxílio à organização de casamentos (dashboard, lista de desejos, convidados, evento, orçamento).

## Documentação

- [Estado do projeto](docs/status.md) — ponto de entrada para andamento e próximos passos.
- [DOCUMENTACAO.md](docs/DOCUMENTACAO.md) — especificação inicial completa (produto, arquitetura, modelo de dados, API, roadmap).
- [docs/specs/](docs/specs/) — especificação por módulo · [docs/adr/](docs/adr/) — decisões de arquitetura.
- [infra/compose/README.md](infra/compose/README.md) — ambiente Docker local.

## Stack (definida)

- Back-end: Spring Boot 3 + Spring Modulith (Java), PostgreSQL, Redis, Flyway.
- Front-end: React 18 + Vite + Zustand + Tailwind + shadcn/ui + Framer Motion.

## Como rodar

```bash
# 1. Stack local completa (uma vez: copie as credenciais de dev)
cp infra/compose/.env.example infra/compose/.env
docker compose -f infra/compose/docker-compose.yml up -d --build

# 2. Testes (unitários + integração — usam o Postgres do compose)
mvn -f apps/api/pom.xml test

# API em http://localhost:8080 · Swagger: http://localhost:8080/swagger-ui.html
```

## Status

Consulte o [estado atualizado do projeto](docs/status.md), que também indica a próxima entrega e suas evidências.
