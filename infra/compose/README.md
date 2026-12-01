# Infra local (Docker Compose)

Ambiente de desenvolvimento do **Auxílio ao Casamento**: Postgres, Redis, RabbitMQ
e (opcional) a API.

## Primeira vez

```bash
cp infra/compose/.env.example infra/compose/.env   # credenciais de dev local
```

O Compose lê `infra/compose/.env` automaticamente e **falha com mensagem clara**
se faltar alguma variável obrigatória (`POSTGRES_PASSWORD`, `RABBITMQ_PASSWORD`,
`JWT_SECRET`). Nunca commite o `.env` (já está no `.gitignore`).

## Comandos

```bash
# Stack completa: postgres, redis, rabbitmq e api — a partir da raiz do repositório
docker compose -f infra/compose/docker-compose.yml up -d --build

# Só a infra (é o que os testes usam)
docker compose -f infra/compose/docker-compose.yml up -d postgres redis rabbitmq

docker compose -f infra/compose/docker-compose.yml ps
docker compose -f infra/compose/docker-compose.yml logs -f api
docker compose -f infra/compose/docker-compose.yml down      # mantém volumes
docker compose -f infra/compose/docker-compose.yml down -v   # apaga os dados
```

## Serviços

| Serviço | Imagem | Porta (só 127.0.0.1) | Volume | Uso |
|---|---|---|---|---|
| `postgres` | postgres:16-alpine | `${POSTGRES_PORT:-5432}` | `pgdata` | banco + Flyway |
| `redis` | redis:7-alpine (AOF) | `${REDIS_PORT:-6379}` | `redisdata` | cache/filas |
| `rabbitmq` | rabbitmq:3.13-management | `${RABBITMQ_PORT:-5672}` / mgmt `15672` | `rabbitmqdata` | eventos/mensagens |
| `api` | build `apps/api` | `${API_PORT:-8080}` | — | Spring Boot |

## Redes

- **`internal`** (`internal: true`): postgres, redis e rabbitmq + api. Isolada —
  nenhum container nessa rede acessa a internet nem é alcançável por rota externa.
- **`edge`**: api (e o futuro front-end em dev).

As portas são publicadas apenas em `127.0.0.1`, então nada fica exposto na rede
local além do necessário.

## Integração com os testes

Os testes de integração (`*IT`) do Maven conectam em `localhost` usando os
defaults de `apps/api/src/main/resources/application.yml`, que coincidem com o
`.env.example`:

```bash
docker compose -f infra/compose/docker-compose.yml up -d   # levantar antes
mvn -f apps/api/pom.xml test
```

## Operação

- **Backup**: `docker compose -f infra/compose/docker-compose.yml exec postgres pg_dump -U auxilio auxilio_casamento > backup.sql`
- **Reset completo**: `down -v` e subir de novo (as migrações do Flyway recriam o schema)
- **Logs**: todos os serviços usam `json-file` com `max-size 10m` / `max-file 3`
  (não enchem o disco)
- **Reinício**: `restart: unless-stopped` em todos — a infra volta sozinha após reboot
