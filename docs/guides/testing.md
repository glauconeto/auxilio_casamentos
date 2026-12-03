# Guia de testes

Este guia descreve como executar e escolher os testes do repositório. As convenções gerais estão em [`AGENTS.md`](../../AGENTS.md); este arquivo reúne o fluxo prático e deve ser atualizado quando os comandos ou a infraestrutura mudarem.

## Pré-requisitos

- Java 21 e Maven 3.9+.
- Docker Compose disponível.
- Arquivo `infra/compose/.env` criado a partir de `.env.example` na primeira execução, conforme [`infra/compose/README.md`](../../infra/compose/README.md).

## Executar a suíte da API

Na raiz do repositório:

```bash
docker compose -f infra/compose/docker-compose.yml up -d postgres redis rabbitmq
mvn -f apps/api/pom.xml test
```

O `pom.xml` configura o Surefire para executar classes `*Test` e `*IT` na fase `test`. Os testes de integração usam os serviços locais do Compose; não usam H2. Portanto, mantenha PostgreSQL, Redis e RabbitMQ disponíveis ao executar a suíte completa.

Para parar os serviços mantendo os dados:

```bash
docker compose -f infra/compose/docker-compose.yml down
```

Não use `down -v` sem intenção de apagar os volumes e dados locais.

## Escolher o nível de teste

- **Unitário (`*Test`)**: regra isolada de serviço, conversões, validações próprias e tratamento de casos limite; prefira Mockito/AssertJ quando houver dependências.
- **HTTP/API**: contrato observável — autenticação, validação, status, headers e formato de resposta. Use o slice Spring apropriado quando não precisar de banco real.
- **Integração (`*IT`)**: interação que depende de PostgreSQL, Flyway, Redis, RabbitMQ ou transações reais. Use o Compose local configurado pelo projeto.
- **Arquitetura**: validar limites entre módulos com Spring Modulith (`ApplicationModules.verify()`).
- **Frontend**: quando `apps/web` existir, seguir seus scripts e estratégia de testes próprios; eles ainda não estão definidos neste guia.

## Para cada feature

1. Converter cada critério de aceite da feature em pelo menos um cenário de teste ou justificar por que não é automatizável.
2. Cobrir o caminho válido, entradas inválidas, falta de autenticação/autorização e efeitos persistidos relevantes.
3. Em testes de integração, preparar e limpar dados para que a ordem de execução não altere o resultado.
4. Executar primeiro os testes diretamente relacionados; antes de concluir uma mudança de backend, executar `mvn -f apps/api/pom.xml test` com a infraestrutura disponível.
5. Registrar no plano da feature quais comandos foram executados e os resultados. Não afirmar que testes passaram se não foram executados.

## Falhas comuns

- **Conexão recusada em `localhost:5432`, `6379` ou `5672`**: confira `docker compose ... ps` e os logs do serviço correspondente.
- **Falha de migration ou `ddl-auto: validate`**: compare as migrações Flyway com as entidades; não altere schema manualmente nem troque para `ddl-auto: update`.
- **Teste passa isolado e falha na suíte**: procure estado compartilhado, dependência de ordem e dados que não foram limpos.

Consulte [`infra/compose/README.md`](../../infra/compose/README.md) para comandos de operação dos serviços locais.
