# Auxílio ao Casamento — Documentação Inicial

> Documento de planejamento e especificação inicial da aplicação de auxílio ao casamento.
> Foco: infraestrutura e back-end, com visão completa do produto para alinhamento entre os membros da equipe.
> Última atualização: 2026-11-27

---

## 1. Visão Geral

**Auxílio ao Casamento** é uma aplicação web (com possibilidade futura de app mobile) que centraliza toda a organização de um casamento em um único lugar, servindo tanto ao casal quanto a profissionais/assessores envolvidos.

O problema que resolve: casamentos exigem coordenação de muitas frentes (convidados, fornecedores, cronograma, orçamento, presentes) e hoje essas informações ficam dispersas em planilhas, grupos de WhatsApp e anotações. A aplicação unifica essas frentes em um **dashboard prático e rápido**, com dados confiáveis e compartilháveis.

### 1.1 Objetivos do produto

- Reduzir o esforço operacional do casal e de assessores durante o planejamento.
- Dar visibilidade em tempo real do orçamento, convidados e cronograma.
- Permitir colaboração (casal, padrinhos, assessores) com permissões adequadas.
- Funcionar bem em mobile (uso em campo, no dia do evento).

### 1.2 Não-escopo (v1)

- Marketplace de fornecedores (fase futura).
- Pagamentos integrados / checkout (fase futura).
- App nativo (v1 é PWA/web responsivo).

---

## 2. Personas

| Persona | Descrição | Permissões principais |
|---|---|---|
| **Casal (owner)** | Noivos, donos do evento | Tudo: CRUD completo, convites, financeiro |
| **Assessor/Planner** | Profissional contratado | Gestão de convidados, evento, fornecedores; leitura de financeiro |
| **Padrinho/Madrinha** | Apoio operacional | Leitura + confirmação de tarefas atribuídas |
| **Convidado** | Acesso via link público | RSVP, lista de desejos (visualização/compra) |
| **Fornecedor** | Acesso limitado | Visualizar seus próprios contratos/pagamentos |

---

## 3. Módulos / Funcionalidades

### 3.1 Dashboard

Informações práticas e rápidas em uma única tela:

- Contagem de convidados (total / confirmados / pendentes / recusados).
- Orçamento: total planejado, gasto, restante, % consumido.
- Próximos marcos (countdown para o casamento, próximas tarefas).
- Alertas: pagamentos vencendo, RSVPs pendentes, tarefas atrasadas.
- Atalhos para ações frequentes (adicionar convidado, registrar gasto).

### 3.2 Lista de desejos do casal (Gift Registry)

- Cadastro de itens com nome, descrição, link, imagem, preço, prioridade.
- Status: disponível / reservado / comprado.
- Reserva anônima por convidados (sem revelar quem comprou, até o casamento).
- Categorias e filtros.
- Compartilhamento via link público.

### 3.3 Gerenciamento de convidados (Guest List)

- Cadastro individual ou importação (CSV/XLSX).
- Campos: nome, contato, grupo/família, mesa, restrições alimentares, acompanhantes.
- RSVP: confirmação, nº de acompanhantes, observações.
- Status de envio de convite (enviado / visualizado / respondido).
- Segmentação por grupos (família noiva, família noivo, amigos, colegas).
- Exportação (CSV/PDF) e impressão de lista.

### 3.4 Gerenciamento do evento (Cerimônia + Festa)

- Dados gerais: data, horários, locais (cerimônia e recepção), endereços.
- Cronograma/timeline do dia (cerimônia, fotos, coquetel, jantar, festa, encerramento).
- Fornecedores vinculados (buffet, decoração, foto/vídeo, música, etc.) com contatos e contratos.
- Checklist de tarefas com responsáveis e prazos.
- Mapa de mesas (layout) — fase 2.
- Cronograma de pagamentos vinculado a fornecedores.

### 3.5 Controle de gastos e custos (Budget)

- Orçamento total e por categoria (cerimônia, festa, vestuário, lua de mel, etc.).
- Registro de despesas com valor, data, categoria, fornecedor, status (previsto / pago / pendente).
- Anexos (notas fiscais, contratos).
- Comparativo planejado vs. realizado.
- Alertas de estouro de orçamento.
- Relatório exportável.

---

## 4. Requisitos Funcionais (resumo)

- RF01 Cadastro e autenticação de usuários (casal e colaboradores).
- RF02 Criação e gestão de um ou mais eventos (casamentos) por conta.
- RF03 Dashboard com métricas agregadas em tempo real.
- RF04 CRUD de convidados com importação/exportação.
- RF05 RSVP público por link tokenizado.
- RF06 CRUD da lista de desejos com reserva anônima.
- RF07 Gestão de fornecedores e contratos.
- RF08 Cronograma do dia do evento.
- RF09 Checklist de tarefas com atribuição.
- RF10 Controle orçamentário por categoria com alertas.
- RF11 Compartilhamento de links públicos (RSVP, lista de desejos).
- RF12 Notificações (e-mail/WhatsApp) — fase 2.
- RF13 Multi-idioma (pt-BR inicial).

## 5. Requisitos Não-Funcionais

- **Performance**: dashboard < 2s; APIs p95 < 300ms.
- **Disponibilidade**: 99.5% (fase inicial).
- **Segurança**: autenticação robusta, autorização por papel, dados sensíveis criptografados em repouso, LGPD.
- **Escalabilidade**: horizontal via containers; banco com réplicas de leitura quando necessário.
- **Acessibilidade**: WCAG 2.1 AA no front.
- **Observabilidade**: logs estruturados, métricas, tracing distribuído.
- **Backup**: backup diário automatizado do banco.

---

## 6. Arquitetura

### 6.1 Visão geral (monólito modular → microserviços futuros)

Na v1, adotamos um **monólito modular** com front-end desacoplado, facilitando evolução para microserviços se necessário.

```mermaid
flowchart LR
    U[Usuários / Convidados] --> CDN[CDN / Edge]
    CDN --> FE[Front-end Web (SPA/PWA)]
    FE --> API[API Gateway / BFF]
    API --> AUTH[Auth Service]
    API --> CORE[Core API (monólito modular)]
    CORE --> DB[(PostgreSQL)]
    CORE --> CACHE[(Redis)]
    CORE --> STORAGE[(Object Storage S3/R2)]
    CORE --> QUEUE[(Fila - e-mails/notifs)]
    QUEUE --> WORKER[Workers]
    WORKER --> EMAIL[Provedor de E-mail]
```

### 6.2 Módulos do back-end (monólito modular — Spring Modulith)

Implementação em **Spring Boot** usando **Spring Modulith**, onde cada módulo é um pacote isolado com sua própria API, domínio e persistência, comunicando-se via chamadas internas e eventos de domínio (Application Events). Isso mantém o monólito simples na v1 e permite extrair módulos para serviços independentes no futuro.

- `auth` — autenticação, sessões, RBAC (Spring Security + JWT).
- `users` — contas, perfis.
- `events` — casamento/evento, locais, cronograma.
- `guests` — convidados, RSVP, grupos, mesas.
- `registry` — lista de desejos.
- `vendors` — fornecedores, contratos.
- `budget` — orçamento, despesas, categorias.
- `tasks` — checklist e tarefas.
- `notifications` — fila de notificações (eventos de domínio → workers).
- `shared` — utilitários, erros, validação, logging.

Cada módulo expõe sua API interna (interfaces públicas) e persiste em tabelas com prefixo do módulo. Comunicação entre módulos via chamadas de serviço internas e eventos de domínio (não HTTP) na v1. Cada módulo possui seu próprio schema/migração (Flyway) e testes de módulo (Spring Modulith).

### 6.3 Front-end

- SPA responsiva (PWA) com SSR opcional.
- Consumo da API via REST (GraphQL considerado para fase 2).
- Estado: cache de servidor (React Query/SWR) + estado local.

---

## 7. Stack Tecnológica (definida)

### 7.1 Back-end

| Camada | Escolha | Observações |
|---|---|---|
| Linguagem | Java (LTS) | Alinhado ao estudo de Spring Boot |
| Framework | Spring Boot 3.x | Base da aplicação |
| Arquitetura modular | Spring Modulith | Módulos isolados, eventos de domínio, testes de módulo |
| Persistência | Spring Data JPA + Hibernate | Repositórios por módulo |
| Migrações | Flyway | Versionamento de schema por módulo |
| Segurança | Spring Security + JWT (access/refresh) | RBAC por papel |
| Validação | Jakarta Bean Validation | DTOs validados |
| Cache | Spring Cache + Redis | Cache de dashboard/métricas |
| Fila/Mensageria | Application Events + RabbitMQ ou Redis (Spring AMQP/Spring Data Redis) | Notificações assíncronas |
| Storage | AWS S3 / Cloudflare R2 (SDK Java) | Anexos e imagens |
| Documentação API | SpringDoc OpenAPI (Swagger) | Contrato gerado a partir do código |
| Observabilidade | Micrometer + OpenTelemetry + Actuator | Métricas, health, tracing |
| Build | Maven ou Gradle (Kotlin DSL) | A definir |
| Testes | JUnit 5, Mockito, Testcontainers | Testes de integração com Postgres/Redis reais |

### 7.2 Front-end

| Camada | Escolha | Observações |
|---|---|---|
| Framework | React 18 | Equipe já usa no dia a dia; viabiliza React Native/Expo no futuro |
| Build/Dev | Vite | HMR rápido |
| Roteamento | TanStack Router ou React Router v6 | A definir |
| Estado global | Zustand | Stores por domínio |
| Estado de servidor | TanStack Query | Cache, refetch, paginação |
| HTTP | Axios | Interceptors para JWT/refresh |
| Estilização | Tailwind CSS | — |
| Componentes | shadcn/ui | Tailwind nativo, sem opinião de estilo |
| Animações | Framer Motion | Animações declarativas, gestos, layout animations |
| Formulários | React Hook Form + Zod | Validação compartilhada com back-end (contrato) |
| PWA | Vite PWA Plugin | Offline parcial |
| Testes | Vitest + Testing Library + Playwright (E2E) | — |
| Mobile futuro | React Native / Expo | Reaproveitamento de lógica e tipos |

> Decisão tomada na Fase 0: React 18 substituiu Vue 3. Motivações principais: familiaridade da equipe, ecossistema para animações (Framer Motion) e caminho direto para mobile via React Native/Expo.

### 7.3 Infra/Deploy

| Camada | Escolha |
|---|---|
| Containerização | Docker (multi-stage) |
| Orquestração inicial | Docker Compose (dev/staging) → Kubernetes se escalar |
| Banco | PostgreSQL gerenciado (Neon/Supabase/RDS) ou self-hosted |
| Cache/Fila | Redis gerenciado |
| CI/CD | GitHub Actions (build, testes, análise, deploy) |
| Observabilidade | Grafana + Prometheus + Loki (ou Datadog) |

> Decisão pendente: hospedagem inicial e provedor de e-mail (SendGrid/Resend/SES).

## 8. Modelo de Dados (ERD inicial)

```mermaid
erDiagram
    USER ||--o{ EVENT_MEMBER : "participa"
    USER ||--o{ EVENT : "cria"
    EVENT ||--o{ EVENT_MEMBER : "tem"
    EVENT ||--o{ GUEST : "tem"
    EVENT ||--o{ REGISTRY_ITEM : "tem"
    EVENT ||--o{ VENDOR : "contrata"
    EVENT ||--o{ TASK : "tem"
    EVENT ||--o{ BUDGET_CATEGORY : "tem"
    EVENT ||--o{ EXPENSE : "tem"
    EVENT ||--o{ SCHEDULE_ITEM : "tem"
    EVENT ||--o{ LOCATION : "tem"

    GUEST }o--|| GUEST_GROUP : "pertence"
    GUEST ||--o{ RSVP : "responde"
    GUEST ||--o{ SEAT_ASSIGNMENT : "tem"

    VENDOR ||--o{ CONTRACT : "possui"
    VENDOR ||--o{ EXPENSE : "vinculado"

    BUDGET_CATEGORY ||--o{ EXPENSE : "classifica"

    TASK }o--|| USER : "atribuído a"

    USER {
        uuid id PK
        string email UK
        string name
        string password_hash
        timestamp created_at
    }
    EVENT {
        uuid id PK
        uuid owner_id FK
        string title
        date wedding_date
        timestamp created_at
    }
    GUEST {
        uuid id PK
        uuid event_id FK
        string name
        string email
        string phone
        uuid group_id FK
        int companions_allowed
        string rsvp_status
        string invite_status
        text dietary_restrictions
    }
    REGISTRY_ITEM {
        uuid id PK
        uuid event_id FK
        string name
        text description
        string url
        string image_url
        decimal price
        string priority
        string status
    }
    VENDOR {
        uuid id PK
        uuid event_id FK
        string name
        string category
        string contact
        text notes
    }
    CONTRACT {
        uuid id PK
        uuid vendor_id FK
        decimal amount
        date signed_at
        date due_date
        string status
    }
    EXPENSE {
        uuid id PK
        uuid event_id FK
        uuid category_id FK
        uuid vendor_id FK
        string description
        decimal amount
        date expense_date
        string status
    }
    BUDGET_CATEGORY {
        uuid id PK
        uuid event_id FK
        string name
        decimal planned_amount
    }
    TASK {
        uuid id PK
        uuid event_id FK
        string title
        text description
        uuid assignee_id FK
        date due_date
        string status
        string priority
    }
    SCHEDULE_ITEM {
        uuid id PK
        uuid event_id FK
        string title
        timestamp start_at
        timestamp end_at
        string location
    }
    LOCATION {
        uuid id PK
        uuid event_id FK
        string type
        string name
        text address
    }
    RSVP {
        uuid id PK
        uuid guest_id FK
        boolean attending
        int companions_count
        text notes
        timestamp responded_at
    }
    EVENT_MEMBER {
        uuid id PK
        uuid event_id FK
        uuid user_id FK
        string role
    }
```

---

## 9. API — Endpoints (rascunho)

Base: `/api/v1`. Autenticação via Bearer token (JWT) ou cookie de sessão.

### Auth
- `POST /auth/register`
- `POST /auth/login`
- `POST /auth/logout`
- `POST /auth/refresh`
- `GET /auth/me`

### Events
- `GET /events` — lista do usuário
- `POST /events`
- `GET /events/:id`
- `PATCH /events/:id`
- `DELETE /events/:id`
- `GET /events/:id/dashboard` — métricas agregadas
- `GET/POST/PATCH/DELETE /events/:id/members`

### Guests
- `GET /events/:id/guests` (filtros, paginação)
- `POST /events/:id/guests`
- `POST /events/:id/guests/import` (CSV/XLSX)
- `GET /events/:id/guests/export`
- `PATCH /guests/:id`
- `DELETE /guests/:id`
- `POST /guests/:id/invite` (envio)
- `GET /rsvp/:token` (público)
- `POST /rsvp/:token`

### Registry
- `GET /events/:id/registry`
- `POST /events/:id/registry`
- `PATCH /registry/:id`
- `DELETE /registry/:id`
- `POST /registry/:id/reserve` (público, anônimo)
- `GET /registry/public/:token` (público)

### Vendors & Contracts
- `GET/POST/PATCH/DELETE /events/:id/vendors`
- `GET/POST/PATCH/DELETE /vendors/:id/contracts`

### Budget
- `GET /events/:id/budget` (categorias + totais)
- `POST /events/:id/budget/categories`
- `GET/POST/PATCH/DELETE /events/:id/expenses`
- `GET /events/:id/budget/report`

### Tasks
- `GET/POST/PATCH/DELETE /events/:id/tasks`

### Schedule & Locations
- `GET/POST/PATCH/DELETE /events/:id/schedule`
- `GET/POST/PATCH/DELETE /events/:id/locations`

### Convenções
- Paginação: `?page=&limit=` com resposta `{ data, meta: { total, page, limit } }`.
- Erros: `{ error: { code, message, details } }` com status HTTP apropriado.
- Validação: schema (Zod) no back-end e front-end.

---

## 10. Fluxos Principais

### 10.1 Onboarding do casal
1. Cadastro → criação de conta.
2. Criação do evento (nome, data, locais).
3. Wizard inicial: orçamento total, categorias sugeridas, importação de convidados.
4. Convite de colaboradores (assessor/padrinhos).

### 10.2 RSVP público
1. Casal gera link tokenizado.
2. Convidado acessa, confirma presença e acompanhantes.
3. Sistema atualiza status e notifica casal.

### 10.3 Reserva de presente
1. Convidado acessa lista pública.
2. Reserva item (anônimo).
3. Casal vê status atualizado; comprador revelado apenas após o casamento (configurável).

### 10.4 Controle de gastos
1. Cadastro de despesa vinculada a categoria/fornecedor.
2. Anexo de comprovante.
3. Dashboard recalcula totais e alertas.

---

## 11. Segurança e Privacidade (LGPD)

- Consentimento explícito no cadastro; política de privacidade.
- Dados de convidados (contato) tratados como dados pessoais: acesso restrito ao casal/assessor.
- Links públicos (RSVP/lista) usam tokens não previsíveis (UUID v4/opaque) com expiração opcional.
- Criptografia em trânsito (TLS) e em repouso (DB + storage).
- Exclusão de conta e exportação de dados (direitos do titular).
- Logs sem dados sensíveis (PII mascarado).
- Rate limiting em endpoints públicos (RSVP, reserva).
- Backup criptografado.

---

## 12. Observabilidade

- Logs estruturados (JSON) com `requestId`, `userId`, `eventId`.
- Métricas: latência, throughput, erros, uso por módulo.
- Tracing distribuído (OpenTelemetry) entre API e workers.
- Alertas: erro 5xx, latência p95, fila de notificações parada, backup falho.
- Auditoria de ações sensíveis (exclusão de dados, alteração de orçamento).

---

## 13. Infraestrutura e Deploy

### 13.1 Ambientes
- `dev` (local via Docker Compose).
- `staging` (espelho de prod, dados sintéticos).
- `prod`.

### 13.2 Infra inicial (decidida)
- Containers Docker; orquestração via Docker Compose (servidor doméstico, fases dev/staging/prod inicial).
- Banco PostgreSQL self-hosted no servidor doméstico.
- Redis self-hosted (cache de dashboard e sessão de refresh token).
- RabbitMQ self-hosted (mensageria entre módulos — notificações assíncronas).
- Storage S3/R2 (a definir provedor; Cloudflare R2 preferido pelo custo zero de egress).
- CDN para assets do front (Cloudflare Pages ou similar).
- CI/CD: GitHub Actions (lint, testes, build, deploy via SSH para o servidor doméstico).
- Provedor de e-mail transacional: Resend.

### 13.3 Backup e DR
- Backup diário do Postgres (retenção 30 dias).
- Backup do storage (versionamento).
- RPO ≤ 24h, RTO ≤ 4h (fase inicial).

---

## 14. Roadmap

### Fase 0 — Fundação (2-3 semanas)
- Setup do repositório (monorepo), lint, testes, CI.
- Auth + criação de evento.
- Modelo de dados inicial + migrações.

### Fase 1 — MVP (4-6 semanas)
- Dashboard básico.
- Gerenciamento de convidados + RSVP público.
- Controle de orçamento (categorias + despesas).
- Lista de desejos (CRUD + reserva).

### Fase 2 — Evento (3-4 semanas)
- Fornecedores e contratos.
- Cronograma do dia + checklist de tarefas.
- Notificações por e-mail.
- Exportações (CSV/PDF).

### Fase 3 — Polimento (2-3 semanas)
- Mapa de mesas.
- PWA offline parcial.
- Multi-idioma.
- Performance e acessibilidade.

### Fase 4 — Futuro
- Marketplace de fornecedores.
- Pagamentos integrados.
- App nativo.
- Analytics avançado.

---

## 15. Métricas de Sucesso

- Tempo médio para cadastrar 100 convidados < 10 min.
- % de RSVPs respondidos ≥ 80% até 2 semanas antes.
- Desvio orçamentário final ≤ 10%.
- NPS dos casais ≥ 40.
- Uptime ≥ 99.5%.

---

## 16. Riscos e Mitigações

| Risco | Impacto | Mitigação |
|---|---|---|
| Adoção baixa por assessores | Alto | Onboarding guiado + importação de planilhas |
| Dados sensíveis de convidados | Alto | RBAC, LGPD, auditoria |
| Estouro de orçamento não detectado | Médio | Alertas automáticos por categoria |
| Pico de acesso no dia do evento | Médio | Cache, CDN, rate limiting, testes de carga |
| Dependência de fornecedor único | Médio | Abstrações e contratos claros |

---

## 17. Decisões Abertas

- [x] Stack back-end: Spring Boot + Spring Modulith (Java).
- [x] Stack front-end: React 18 + Vite + TypeScript.
- [x] Componentes UI: shadcn/ui (React).
- [x] Animações: Framer Motion.
- [x] Mensageria: RabbitMQ (dead-letter queue, replay, múltiplos módulos).
- [x] Hospedagem inicial: servidor doméstico (self-hosted) via Docker Compose.
- [x] Banco inicial: PostgreSQL self-hosted no servidor doméstico.
- [x] Provedor de e-mail: Resend (free tier 3k/mês, API simples, sem configuração SMTP).
- [x] Estratégia de auth: próprio (Spring Security + JWT access + refresh opaco).
- [x] Suporte a múltiplos casamentos por conta: sim (já previsto no modelo de dados).
- [x] Nível de anonimato na reserva de presentes: nome visível ao casal, e-mail oculto até data do casamento.
- [x] Build: Maven (mantido — já em uso, sem motivo concreto para migrar).
- [x] Monorepo vs. repos separados: monorepo. Repos separados só fazem sentido se os módulos virarem microsserviços independentes com times distintos.
- [ ] Infra em cloud (fase futura): provider a definir quando sair do servidor doméstico.

---

## 18. Glossário

- **Evento/Casamento**: entidade central que agrupa convidados, orçamento, fornecedores, cronograma.
- **RSVP**: resposta de confirmação de presença.
- **Registry**: lista de desejos/presentes.
- **Owner**: casal dono do evento.
- **Assessor/Planner**: profissional que gerencia o evento.
- **Token público**: link não autenticado para RSVP/lista de desejos.

---

## 19. Estrutura de Pastas (proposta — monorepo)

```
apps/
  web/                    # front-end (React 18 + Vite)
  api/                    # back-end (Spring Boot + Spring Modulith)
    src/main/java/.../
      auth/
      users/
      events/
      guests/
      registry/
      vendors/
      budget/
      tasks/
      notifications/
      shared/
    src/main/resources/
      db/migration/        # Flyway (por módulo)
packages/
  shared/                 # tipos/contratos (OpenAPI gerado), validações
infra/
  docker/
  compose/
docs/
  adr/                    # Architecture Decision Records
```

---

## 20. Próximos Passos

1. Validar este documento com o colega e preencher as decisões abertas.
2. Criar repositório (monorepo) e setup inicial (Fase 0).
3. Escrever ADRs para decisões de stack.
4. Definir contrato de API (OpenAPI) antes de codificar.
5. Prototipar o dashboard e fluxo de RSVP para validar UX.

---

*Documento inicial — sujeito a revisão conforme evolução do produto.*
