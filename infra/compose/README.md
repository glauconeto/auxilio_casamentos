# Infra local (Docker Compose)

Ambiente de desenvolvimento do **Auxílio ao Casamento**: Postgres, Redis e a API
(opcional). Mensageria fica fora da infra por ora ([ADR-009](../../docs/adr/ADR-009-mensageria-adiada.md)).

## Primeira vez

```bash
cp infra/compose/.env.example infra/compose/.env   # credenciais de dev local
# o segredo do JWT não tem valor padrão: gere o seu
sed -i "s|^JWT_SECRET=.*|JWT_SECRET=$(openssl rand -hex 32)|" infra/compose/.env
```

O Compose lê `infra/compose/.env` automaticamente e **falha com mensagem clara**
se faltar alguma variável obrigatória (`POSTGRES_PASSWORD`, `JWT_SECRET`), mesmo
em comandos que só sobem `postgres` e `redis`. Nunca commite o `.env` (já está no `.gitignore`).

`JWT_SECRET` vem vazio no `.env.example` de propósito. A API também recusa subir
com ele em branco, com menos de 32 bytes ou com o valor de exemplo público
(`auth.md` §6): um `.env` antigo, copiado quando o exemplo trazia um segredo,
precisa de um segredo novo.

## Comandos

```bash
# Stack completa: postgres, redis e api — a partir da raiz do repositório
docker compose -f infra/compose/docker-compose.yml up -d --build

# Só a infra (é o que os testes usam)
docker compose -f infra/compose/docker-compose.yml up -d postgres redis

docker compose -f infra/compose/docker-compose.yml ps
docker compose -f infra/compose/docker-compose.yml logs -f api
docker compose -f infra/compose/docker-compose.yml down      # mantém volumes
docker compose -f infra/compose/docker-compose.yml down -v   # apaga os dados
```

## Serviços

| Serviço | Imagem | Porta (só 127.0.0.1) | Volume | Uso |
|---|---|---|---|---|
| `postgres` | postgres:16-alpine | `${POSTGRES_PORT:-5432}` | `pgdata` | banco + Flyway |
| `redis` | redis:7-alpine (sem persistência) | `${REDIS_PORT:-6379}` | — | contadores de rate limit e cache (nunca fonte da verdade) |
| `api` | build `apps/api` | `${API_PORT:-8080}` | — | Spring Boot |

## Rede

Todos os serviços ficam na rede padrão do projeto. Ela não usa `internal: true`:
o Docker não publica portas em rede interna, e os testes executados no host
precisam de `localhost:5432/6379`. As portas são publicadas apenas em
`127.0.0.1`, então nada fica exposto na rede local.

## Integração com os testes

Os testes de integração (`*IT`) do Maven conectam em `localhost` usando os
defaults de `apps/api/src/main/resources/application.yml`, que coincidem com o
`.env.example`:

```bash
docker compose -f infra/compose/docker-compose.yml up -d postgres redis   # levantar antes
mvn -f apps/api/pom.xml test
```

Branches ou worktrees paralelos usam um banco próprio (`DB_NAME`), para que as
migrações de um não interfiram no outro:

```bash
docker compose -f infra/compose/docker-compose.yml exec postgres createdb -U auxilio auxilio_minha_branch
DB_NAME=auxilio_minha_branch mvn -f apps/api/pom.xml test
```

## Documentação OpenAPI (Swagger)

`SPRINGDOC_ENABLED` controla a UI (`/swagger-ui.html`) e a spec
(`/v3/api-docs`): com `true` (padrão do `.env.example`, só para dev) ambas são
anônimas; sem a variável ou com `false` o padrão é desligado e as rotas
respondem 404. A suíte JUnit não testa o repasse da variável pelo Compose —
para conferir na stack completa:

```bash
SPRINGDOC_ENABLED=true docker compose -f infra/compose/docker-compose.yml up -d --build api
curl -s http://127.0.0.1:8080/v3/api-docs | head -c 200     # 200: documento OpenAPI
docker compose -f infra/compose/docker-compose.yml up -d --build api   # sem a variável: 404
curl -s http://127.0.0.1:8080/v3/api-docs                    # {"error":{"code":"NOT_FOUND",...
```

## Proxy reverso

Com um proxy à frente da API, liste o IP ou a faixa CIDR dele em `TRUSTED_PROXIES`,
separando vários por vírgula. O proxy precisa acrescentar ou sobrescrever
`X-Forwarded-For`. Sem a variável, os headers são ignorados e, atrás de um proxy,
todos os clientes dividem o mesmo limite de requisições.

## Operação

- **Backup**: `docker compose -f infra/compose/docker-compose.yml exec postgres pg_dump -U auxilio auxilio_casamento > backup.sql`
- **Reset completo**: `down -v` e subir de novo (as migrações do Flyway recriam o schema)
- **Logs**: todos os serviços usam `json-file` com `max-size 10m` / `max-file 3`
  (não enchem o disco)
- **Healthcheck**: todos os serviços têm um; a `api` só sobe depois que postgres
  e redis estão saudáveis
- **Reinício**: `restart: unless-stopped` em todos — a infra volta sozinha após reboot
