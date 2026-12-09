# Guia de testes

Este guia descreve como escolher, executar e identificar os testes do repositório. As convenções gerais estão em [`AGENTS.md`](../../AGENTS.md); quando testes são exigidos e como o resultado é registrado, no [fluxo do second brain](second-brain.md).

## Pré-requisitos

- Java 21 e Maven 3.9+.
- Docker Compose disponível.
- Arquivo `infra/compose/.env` criado a partir de `.env.example` na primeira execução, conforme [`infra/compose/README.md`](../../infra/compose/README.md).

## Executar a suíte da API

Na raiz do repositório:

```bash
docker compose -f infra/compose/docker-compose.yml up -d postgres redis
mvn -f apps/api/pom.xml test
```

O `pom.xml` configura o Surefire para executar classes `*Test` e `*IT` na fase `test`. Os testes `*IT` usam os serviços locais do Compose; não usam H2 nem Testcontainers. Mantenha PostgreSQL e Redis disponíveis ao executar a suíte completa. Quando o storage for implementado, o emulador S3 entra no Compose.

Antes de abrir um PR, rode também o lint de formatação, que o CI exige; `verify` executa a suíte e o lint:

```bash
mvn -f apps/api/pom.xml verify
mvn -f apps/api/pom.xml spotless:apply   # corrige a formatação apontada
```

Sem Java e Maven no host, rode o Maven em contêiner, com a rede do host (para alcançar `localhost:5432` e `6379`) e o seu usuário (para não deixar arquivos de `root` em `target/`):

```bash
docker run --rm --network host --user "$(id -u):$(id -g)" \
  -e HOME=/tmp/home -e MAVEN_CONFIG=/tmp/home/.m2 -v ~/.m2:/tmp/home/.m2 \
  -v "$PWD/apps/api":/workspace -w /workspace \
  maven:3.9-eclipse-temurin-21 mvn -B -Duser.home=/tmp/home verify
```

Para parar os serviços mantendo os dados:

```bash
docker compose -f infra/compose/docker-compose.yml down
```

Não use `down -v` sem intenção de apagar os volumes e dados locais.

## Níveis de teste

O sufixo da classe indica a infraestrutura: `*IT` usa o Compose; `*Test` não usa.

| Nível | Classe | Compose | Para quê |
|---|---|---|---|
| Unitário | `*Test` | não | Regra isolada de serviço, conversões, validações próprias e casos limite; Mockito e AssertJ quando houver dependências. |
| HTTP em slice | `*ControllerTest` (`@WebMvcTest`) | não | Contrato observável: autenticação, validação, status, headers e formato de resposta, sem banco real. |
| Integração | `*IT` (inclui `*ControllerIT`) | infraestrutura (`postgres`, `redis`) | O que depende de PostgreSQL, Flyway, Redis ou transações reais, inclusive contrato HTTP de ponta a ponta. |
| Arquitetura | `*Test` | não | Limites entre módulos com Spring Modulith (`ApplicationModules.verify()`). |
| Sistema | suíte completa e stack completa | tudo | Regressão de tudo o que foi entregue e cenários que só se provam no ambiente real. |

Como teste de contrato HTTP de um endpoint, vale tanto `*ControllerTest` quanto `*ControllerIT`.

Quando `apps/web` existir, o front-end segue os scripts e a estratégia de testes próprios.

### Teste de sistema

É a combinação de duas coisas:

1. A **suíte completa** (`mvn -f apps/api/pom.xml test`) com a infraestrutura de pé.
2. A **stack completa de pé e saudável**, para executar os cenários `manual:`:

```bash
docker compose -f infra/compose/docker-compose.yml up -d --build
docker compose -f infra/compose/docker-compose.yml ps        # todos os serviços "healthy"
curl -fsS http://127.0.0.1:8080/actuator/health              # "status":"UP"
```

Se `API_PORT` for alterada no `.env`, ajuste a porta do `curl`.

## Ligar testes a critérios e cenários

Cada critério (`AC-nn`) e cenário (`AV-nn`) de uma feature é ligado ao código por `@Tag` do JUnit, com o slug da feature como prefixo. A anotação é repetível, e um teste pode provar vários IDs:

```java
@Test
@Tag("<slug>.AC-01")
@Tag("<slug>.AV-01")
@DisplayName("descrição do comportamento, em português")
void nomeDoMetodo() { ... }
```

- O `@DisplayName` continua em português; a ligação é a tag, não o nome do método ou da classe.
- Escreva o valor como **texto literal** dentro de `@Tag`: o script não resolve constantes. Tags em comentários não contam.
- As tags ficam em `apps/*/src/test`.
- Linha de critério ou cenário com `manual:` dispensa tag.
- Teste de regressão de um bug leva a tag do critério violado, quando houver.
- Asserção que muda de sentido recebe tag nova (ver [fluxo](second-brain.md), seção 9).

Executar apenas os testes de um ID:

```bash
mvn -f apps/api/pom.xml test -Dgroups=<slug>.AC-01
```

Confira no resultado se `Tests run:` é maior que zero: um filtro que não alcança nenhum teste não prova nada. Se os testes filtrados forem `*IT`, a infraestrutura continua necessária. O filtro serve para o ciclo de desenvolvimento; a entrega exige a suíte completa.

## Banco próprio por branch ou worktree

Branches e worktrees paralelos compartilham os serviços do Compose (o nome do projeto é fixo) e, por padrão, o mesmo banco: a migração de um pode quebrar a suíte do outro. Cada um usa um banco próprio. `application.yml` monta a URL do banco com `DB_NAME` (padrão `auxilio_casamento`).

Criar o banco (uma vez), com o serviço `postgres` de pé:

```bash
docker compose -f infra/compose/docker-compose.yml exec postgres createdb -U auxilio auxilio_minha_branch
```

Rodar a suíte contra ele; o Flyway aplica as migrações:

```bash
DB_NAME=auxilio_minha_branch mvn -f apps/api/pom.xml test
```

- Se `POSTGRES_USER` for diferente de `auxilio` no `.env`, use esse usuário no `-U` e informe `DB_USER` (e `DB_PASSWORD`) ao Maven.
- O serviço `api` do Compose **não** lê `DB_NAME` do host: o `docker-compose.yml` o define a partir de `POSTGRES_DB`. Para subir a stack completa contra o banco da branch, depois de criá-lo:

  ```bash
  POSTGRES_DB=auxilio_minha_branch docker compose -f infra/compose/docker-compose.yml up -d --build
  ```

- Há uma única stack local: o Redis é compartilhado, e só uma `api` fica de pé por vez.
- Um worktree novo não tem o `infra/compose/.env` (arquivo ignorado pelo Git): crie-o a partir de `.env.example` ou copie o seu.

## Para cada feature

1. Dar a cada critério pelo menos um cenário de teste, ou justificar com `manual:`.
2. Cobrir o caminho válido, entradas inválidas, falta de autenticação ou autorização e efeitos persistidos relevantes.
3. Em testes de integração, preparar e limpar dados para que a ordem de execução não altere o resultado.
4. Executar primeiro os testes diretamente relacionados; antes de concluir uma mudança de backend, executar a suíte completa.
5. Registrar comandos e resultados reais na feature. Não afirmar que testes passaram se não foram executados.

## Falhas comuns

- **Conexão recusada em `localhost:5432` ou `6379`**: confira `docker compose ... ps` e os logs do serviço correspondente.
- **Banco inexistente ao usar `DB_NAME`**: crie o banco antes, como acima.
- **Falha de migration ou `ddl-auto: validate`**: compare as migrações Flyway com as entidades; não altere schema manualmente nem troque para `ddl-auto: update`. Se o banco recebeu migrações de outra branch, use um banco próprio.
- **Teste passa isolado e falha na suíte**: procure estado compartilhado, dependência de ordem e dados que não foram limpos.

Consulte [`infra/compose/README.md`](../../infra/compose/README.md) para comandos de operação dos serviços locais.
