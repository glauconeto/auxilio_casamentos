# AGENTS.md — Convenções do Projeto Auxílio ao Casamento

Este arquivo orienta agentes (e desenvolvedores) sobre padrões, convenções e boas práticas do repositório.

## 1. Visão geral

- Monorepo com back-end (`apps/api`) em **Spring Boot 3 + Spring Modulith (Java 21)** e front-end (`apps/web`) em **React 18 + Vite + TypeScript**.
- Banco: **PostgreSQL** + **Flyway** para migrações.
- Cache: **Redis** (contadores de rate limit). Mensageria fora da infra por ora ([ADR-009](docs/adr/ADR-009-mensageria-adiada.md)).
- Infra local: **Docker Compose** em `infra/compose`.
- Documentação de produto: `docs/DOCUMENTACAO.md`.

## 2. Estrutura do repositório

```
apps/
  api/            # Spring Boot (Maven)
  web/            # React 18 (Vite)
infra/
  compose/        # docker-compose.yml
docs/
  status.md       # estado, prioridades e divergências
  DOCUMENTACAO.md # produto: visão, requisitos, fluxos, LGPD, roadmap
  specs/          # comportamento esperado por módulo
  adr/            # Architecture Decision Records
  guides/         # fluxo do second brain e testes
  features/
    FEATURE_TEMPLATE.md
    open/         # features em curso
    delivered/    # registros de entrega (congelados)
scripts/
  check-docs.sh   # verificação da documentação
```

- Não misturar código de front e back em um mesmo módulo.
- Módulos do back-end são pacotes diretos de `com.auxiliocasamento` (Spring Modulith): `auth`, `users`, `events`, `guests`, `registry`, `vendors`, `budget`, `tasks`, `notifications`, `shared`.

## 3. Back-end (Spring Boot)

### 3.1 Convenções gerais
- Java **21 (LTS)**. Usar records para DTOs quando fizer sentido.
- Injeção de dependência por **construtor** (Lombok `@RequiredArgsConstructor` ou construtor explícito). Evitar `@Autowired` em campos.
- Nunca expor entidades JPA diretamente na API — usar DTOs.
- Lógica de negócio em **services**; controllers finos (validação + delegação).
- Módulos não acessam internals de outros módulos: apenas interfaces públicas. Validar com `ApplicationModules.verify()` nos testes.

### 3.2 Nomenclatura
- Pacotes: `com.auxiliocasamento.<modulo>.{api,application,domain,infrastructure,dto}`.
- Controllers: `*Controller`. Services: `*Service`. Repositories: `*Repository`.
- DTOs de entrada: `*Request` / `*CreateRequest` / `*UpdateRequest`. Saída: `*Response`.
- Exceções de domínio: `*Exception` (ex.: `EmailAlreadyInUseException`).

### 3.3 API REST
- Base path: `/api/v1`.
- Recursos no plural: `/events`, `/guests`, `/expenses`.
- Paginação: parâmetros, envelope, limites e quais listagens são paginadas seguem [`docs/specs/api.md`](docs/specs/api.md) §4 e a spec do módulo.
- Erros: `{ error: { code, message, details } }` com status HTTP apropriado.
- Validação: Jakarta Bean Validation nos DTOs (`@NotBlank`, `@Email`, `@Size`, etc.).
- Datas em ISO-8601 (UTC). Valores monetários como `BigDecimal`.

### 3.4 Persistência
- Hibernate `ddl-auto: validate` (nunca `update`/`create` em prod).
- Toda alteração de schema via **Flyway** (`V{n}__descricao.sql`), por módulo quando possível.
- Número de migração não é reservado em spec nem em plano: escolhe-se na implementação, olhando `db/migration`. Migração presente na `main` está congelada; a ainda não integrada deve ser renumerada antes do merge, se houver colisão. Branches/worktrees paralelos usam `DB_NAME` próprio (ver [`infra/compose/README.md`](infra/compose/README.md)).
- Tabelas não exigem prefixo de módulo; cada spec declara as tabelas que possui.
- Repositórios Spring Data JPA. Queries complexas via `@Query` ou Specification — evitar SQL nativo salvo necessidade.
- Transações: `@Transactional` no service; leitura com `@Transactional(readOnly = true)`.

### 3.5 Segurança
- Stateless (sem sessão server-side). JWT access (curto) + refresh opaco (hash no banco, rotação).
- `SecurityFilterChain` configurado em `auth/infrastructure`.
- CORS explícito para origens do front (env `CORS_ALLOWED_ORIGINS`).
- Nunca logar senhas/tokens/PII. Mascarar em logs.

### 3.6 Observabilidade
- Logs estruturados (JSON) com `requestId`, `userId`, `eventId`.
- Actuator: expor apenas `health,info,prometheus`; quem acessa cada rota está em [`docs/specs/auth.md`](docs/specs/auth.md) §7.
- Métricas via Micrometer.

## 4. Maven

- Build tool: **Maven 3.9+** (usar o Maven do IntelliJ em `/home/neto/.local/share/JetBrains/IntelliJIdea2026.2/maven-plugin/lib/maven3/bin/mvn` se não houver `mvn` no PATH).
- Comandos comuns:
  - Compilar: `mvn compile`
  - Testes: `mvn test`
  - Rodar: `mvn spring-boot:run` (exige `JWT_SECRET` no ambiente)
  - Package: `mvn package -DskipTests`
  - Lint (formatação): `mvn spotless:check`; corrigir com `mvn spotless:apply`. O `mvn verify` executa testes e lint.
- Formatação Java: **Spotless** com palantir-java-format e remoção de imports não usados. Não formatar à mão contra o formatador.
- Dependências: adicionar no `pom.xml` com versão gerenciada pelo BOM quando possível.
- Não commitar `target/`.

## 5. Testes

- Framework: **JUnit 5** + **Mockito** + **AssertJ**.
- Testes de integração: rodam contra o ambiente do **Docker Compose** (`infra/compose/docker-compose.yml`), usando Postgres/Redis locais já subidos. Nunca usar H2 para validar comportamento de produção.
  - Levantar antes: `docker compose -f infra/compose/docker-compose.yml up -d postgres redis`
  - Os defaults de `application.yml` já apontam para `localhost:5432` / `localhost:6379`; Flyway aplica as migrações no banco do compose durante o teste.
- Testes de módulo: **Spring Modulith** (`spring-modulith-starter-test`).
- Cobertura mínima sugerida: 70% em services.
- Nomenclatura (o sufixo indica a infraestrutura):
  - `*IT`: usa o Compose (inclui `*ControllerIT`).
  - `*Test`: não usa o Compose (unitários e slices `@WebMvcTest`, como `*ControllerTest`).
  - Como teste de contrato HTTP de um endpoint, vale qualquer um dos dois.
- Sem Testcontainers; um emulador S3 entra no Compose quando o storage for implementado.
- Testes devem ser independentes e não depender de ordem.
- O CI (`.github/workflows/ci.yml`) roda em todo push na `main` e em PR para a `main`: `scripts/check-docs.sh`, `shellcheck` em `scripts/`, `mvn verify` contra o Compose e o build da imagem da API. Execução vermelha não entra na `main`.
- Usar `@SpringBootTest` com parcimônia; preferir slices (`@WebMvcTest`; `@DataJpaTest` precisa do banco do Compose, portanto é `*IT`).
- Guia prático e ligação entre testes e critérios de aceite: [`docs/guides/testing.md`](docs/guides/testing.md) e [`docs/guides/second-brain.md`](docs/guides/second-brain.md).

## 6. Swagger / OpenAPI

- Biblioteca: **SpringDoc OpenAPI** (`springdoc-openapi-starter-webmvc-ui`).
- UI em `/swagger-ui.html`, spec em `/v3/api-docs`, servidas e públicas somente com `SPRINGDOC_ENABLED=true` (padrão `false`; ligada no dev, desligada em produção; desabilitadas respondem 404). Contrato em [`docs/specs/api.md`](docs/specs/api.md) §12.
- Documentar controllers com `@Tag`, `@Operation`, `@ApiResponse`.
- DTOs com `@Schema` (descrição, exemplo).
- Manter o contrato estável; mudanças breaking exigem versão `/api/v2`.

## 7. Front-end (React 18)

### 7.1 Stack
- React 18 + TypeScript. Componentes funcionais com hooks.
- Build: Vite. Estado de servidor: TanStack Query. Estado global: Zustand.
- Roteamento: TanStack Router (ver [`docs/specs/frontend.md`](docs/specs/frontend.md)).
- HTTP: Axios com interceptors (JWT + refresh).
- Estilo: Tailwind CSS. Componentes: shadcn/ui.
- Animações: Framer Motion.
- Formulários: React Hook Form + Zod.
- Testes: Vitest + Testing Library + Playwright (E2E).
- Mobile futuro: React Native / Expo (compartilhamento de lógica e tipos).

### 7.2 Convenções
- Componentes em `PascalCase.tsx`. Hooks customizados em `useXxx.ts`.
- Stores Zustand por domínio: `useAuthStore`, `useEventsStore`.
- Chamadas HTTP centralizadas em `services/*.ts` (não chamar Axios diretamente em componentes).
- Tipos compartilhados com o back-end via OpenAPI gerado (ou `packages/shared`).
- Evitar `any`; preferir tipos explícitos.

## 8. Docker / Infra

- `infra/compose/docker-compose.yml` sobe Postgres, Redis e a API (`up -d`).
- Primeira vez: `cp infra/compose/.env.example infra/compose/.env` e gere o `JWT_SECRET` — o Compose falha com mensagem clara se faltar variável obrigatória. Detalhes em `infra/compose/README.md`.
- Comandos:
  ```bash
  docker compose -f infra/compose/docker-compose.yml up -d --build                # stack completa
  docker compose -f infra/compose/docker-compose.yml up -d postgres redis           # só infra (antes dos testes)
  docker compose -f infra/compose/docker-compose.yml down                         # mantém volumes
  docker compose -f infra/compose/docker-compose.yml down -v                      # apaga dados
  ```
- Rede padrão do projeto (sem redes nomeadas). Não usar `internal: true`: o Docker não publica portas em rede interna e os testes em host precisam de `localhost:5432/6379`.
- Portas publicadas somente em `127.0.0.1`; volume nomeado só para dados que são fonte da verdade (`pgdata`; o Redis roda sem persistência); `restart: unless-stopped`, healthchecks e log rotativo (`10m` × `3`) em todos.
- Dockerfile multi-stage (cache do `pom.xml` → Maven build → JRE runtime, usuário não-root).
- Variáveis de ambiente com defaults de dev em `application.yml`; produção via env. Exceção: `JWT_SECRET` não tem default ([`docs/specs/auth.md`](docs/specs/auth.md) §6).
- Não commitar segredos; usar `.env` (ignorado) ou secrets do orquestrador.

## 9. Git

- Branch principal: `main`.
- Commits no padrão Conventional Commits: `feat:`, `fix:`, `chore:`, `docs:`, `test:`, `refactor:`.
- Mensagens em português ou inglês, consistentes (preferir inglês para commits técnicos).
- Um commit por mudança lógica. Não commitar `target/`, `.idea/`, `.env`.

## 10. Documentação

- Um fato, um dono: comportamento esperado em `docs/specs/`, motivo em `docs/adr/`, estado e prioridades em `docs/status.md`, produto em `docs/DOCUMENTACAO.md`. Em vez de copiar, linkar.
- Specs, ADRs, `docs/DOCUMENTACAO.md`, `AGENTS.md` e READMEs não registram andamento.
- Decisão de arquitetura: ADR novo em `docs/adr/`; ADR aceito não é reescrito.
- Atualizar `docs/DOCUMENTACAO.md` quando o produto mudar e `README.md` quando a forma de executar mudar.

## 11. Segurança e LGPD

- Nunca logar PII, senhas ou tokens.
- Links públicos (RSVP/lista) usam tokens opacos com expiração opcional.
- Rate limiting em endpoints públicos.
- Backup criptografado.

## 12. O que NÃO fazer

- Não usar `ddl-auto: update/create` em produção.
- Não expor entidades JPA na API.
- Não acessar internals de outros módulos.
- Não commitar segredos.
- Não usar H2 em testes de integração.
- Não chamar Axios diretamente em componentes React.

## 13. Fluxo do second brain

- Para qualquer tarefa que altere comportamento, siga o [fluxo do second brain](docs/guides/second-brain.md), começando por [`docs/status.md`](docs/status.md). Features em curso ficam em `docs/features/open/`; registros de entrega, em `docs/features/delivered/`.
- **Antes de concluir qualquer tarefa**, rode `scripts/check-docs.sh` e resolva as falhas.
- Não declare algo implementado ou testado sem evidência no repositório e sem executar a verificação correspondente.
