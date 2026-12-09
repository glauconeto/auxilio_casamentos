# Auxílio ao Casamento — Documentação de Produto

> Visão de produto: objetivos, requisitos, fluxos, privacidade e roadmap, para alinhamento entre os membros da equipe.
> O comportamento esperado de cada módulo está nas [specs](specs/), os motivos das decisões nos [ADRs](adr/) e o andamento no [status](status.md).

---

## 1. Visão Geral

**Auxílio ao Casamento** é uma aplicação web (com possibilidade futura de app mobile) que centraliza toda a organização de um casamento em um único lugar, servindo tanto ao casal quanto a profissionais/assessores envolvidos.

O problema que resolve: casamentos exigem coordenação de muitas frentes (convidados, fornecedores, cronograma, orçamento, presentes) e hoje essas informações ficam dispersas em planilhas, grupos de WhatsApp e anotações. A aplicação unifica essas frentes em um **dashboard prático e rápido**, com dados confiáveis e compartilháveis.

### 1.1 Objetivos do produto

- Reduzir o esforço operacional do casal e de assessores durante o planejamento.
- Dar visibilidade em tempo real do orçamento, convidados e cronograma.
- Permitir que o casal organize o casamento junto, com acesso compartilhado ao evento.
- Funcionar bem em mobile (uso em campo, no dia do evento).

### 1.2 Não-escopo (v1)

- Marketplace de fornecedores (fase futura).
- Pagamentos integrados / checkout (fase futura).
- App nativo (v1 é PWA/web responsivo).

---

## 2. Personas

| Persona | Descrição | Permissões principais |
|---|---|---|
| **Casal (owner)** | Noivos; até duas pessoas por evento, que entram por convite de link | Tudo: CRUD completo, convites, financeiro; apagar o evento é só do titular |
| **Convidado** | Acesso via link público | RSVP, lista de desejos (visualização/compra) |

Assessor/planner, padrinhos e fornecedores não têm acesso próprio no MVP: eles voltam como papéis quando houver fluxo para eles ([ADR-010](adr/ADR-010-papel-unico-no-mvp.md)).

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
- Reserva anônima por convidados, sem necessidade de conta: o casal vê o nome informado; o e-mail fica oculto até a data do casamento.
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
- Mapa de mesas (layout) — posterior (ver [roadmap](#14-roadmap)).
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

- RF01 Cadastro e autenticação de usuários (o casal).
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
- **Segurança**: autenticação robusta, autorização por participação no evento, dados sensíveis criptografados em repouso, LGPD.
- **Escalabilidade**: horizontal via containers; banco com réplicas de leitura quando necessário.
- **Acessibilidade**: WCAG 2.1 AA no front.
- **Observabilidade**: logs estruturados, métricas, tracing distribuído.
- **Backup**: backup diário automatizado do banco.

---

## 6. Arquitetura

### 6.1 Visão geral (monólito modular → microserviços futuros)

Na v1, adotamos um **monólito modular** com front-end desacoplado, facilitando evolução para microserviços se necessário. Motivos e consequências: [ADR-001](adr/ADR-001-monolito-modular.md) (monólito modular), [ADR-002](adr/ADR-002-monorepo.md) (monorepo) e [ADR-009](adr/ADR-009-mensageria-adiada.md) (mensageria).

### 6.2 Módulos do back-end (monólito modular — Spring Modulith)

A lista de módulos e as regras de fronteira estão no [AGENTS.md](../AGENTS.md) (§2 e §3). Responsabilidades, contratos e dados de cada módulo estão na spec correspondente: [auth](specs/auth.md), [users](specs/users.md), [events](specs/events.md), [guests](specs/guests.md), [registry](specs/registry.md), [vendors](specs/vendors.md), [budget](specs/budget.md), [tasks](specs/tasks.md), [notifications](specs/notifications.md) e [shared](specs/shared.md).

### 6.3 Front-end

SPA responsiva (PWA), com SSR opcional; GraphQL é considerado para a Fase 2. Contrato do front-end: [spec frontend](specs/frontend.md).

---

## 7. Stack Tecnológica

### 7.1 Back-end

Stack e convenções: [AGENTS.md](../AGENTS.md) (§3 a §6). Motivos: [ADR-001](adr/ADR-001-monolito-modular.md), [ADR-009](adr/ADR-009-mensageria-adiada.md) e [ADR-005](adr/ADR-005-auth-proprio.md).

### 7.2 Front-end

Stack e convenções: [AGENTS.md](../AGENTS.md) (§7) e [spec frontend](specs/frontend.md). Motivo da escolha do React: [ADR-003](adr/ADR-003-react-frontend.md).

### 7.3 Infra/Deploy

Ambiente local: [infra/compose/README.md](../infra/compose/README.md). Hospedagem e deploy: [ADR-006](adr/ADR-006-hosting-self-hosted.md) e §13.

---

## 8. Modelo de Dados

O modelo de dados esperado está na spec de cada módulo ([docs/specs](specs/)), que declara as tabelas que possui. O schema aplicado é o das [migrações Flyway](../apps/api/src/main/resources/db/migration/).

---

## 9. API — Endpoints

Convenções que valem para toda a API (base path, autenticação, envelope, paginação, erros, rate limiting): [spec api](specs/api.md). Os endpoints de cada módulo estão na sua spec: [auth](specs/auth.md), [users](specs/users.md), [events](specs/events.md) (inclui dashboard, membros, locais e cronograma), [guests](specs/guests.md) (inclui RSVP), [registry](specs/registry.md), [vendors](specs/vendors.md) (inclui contratos), [budget](specs/budget.md), [tasks](specs/tasks.md) e [notifications](specs/notifications.md).

---

## 10. Fluxos Principais

### 10.1 Onboarding do casal
1. Cadastro → criação de conta.
2. Criação do evento (nome, data, locais).
3. Wizard inicial: orçamento total, categorias sugeridas, importação de convidados.
4. Convite do(a) parceiro(a) por link, que precisa ser aceito.

### 10.2 RSVP público
1. Casal gera link tokenizado.
2. Convidado acessa, confirma presença e acompanhantes.
3. Sistema atualiza status e notifica casal.

### 10.3 Reserva de presente
1. Convidado acessa lista pública.
2. Reserva item sem criar conta, informando o nome (e-mail opcional).
3. Casal vê o status atualizado e o nome informado; o e-mail fica oculto até a data do casamento (configurável).

### 10.4 Controle de gastos
1. Cadastro de despesa vinculada a categoria/fornecedor.
2. Anexo de comprovante.
3. Dashboard recalcula totais e alertas.

---

## 11. Segurança e Privacidade (LGPD)

- Consentimento explícito no cadastro; política de privacidade.
- Dados de convidados (contato) tratados como dados pessoais: acesso restrito ao casal.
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
- Ferramentas pretendidas: Grafana + Prometheus + Loki (ou Datadog).

---

## 13. Infraestrutura e Deploy

### 13.1 Ambientes
- `dev` (local via Docker Compose).
- `staging` (espelho de prod, dados sintéticos).
- `prod`.

### 13.2 Infra inicial
- Hospedagem, banco, orquestração e deploy: [ADR-006](adr/ADR-006-hosting-self-hosted.md). Mensageria: [ADR-009](adr/ADR-009-mensageria-adiada.md). E-mail transacional: [spec notifications](specs/notifications.md).
- Object storage compatível com S3 (provedor a definir; Cloudflare R2 preferido pelo custo zero de egress).
- CDN para assets do front (Cloudflare Pages ou similar).

### 13.3 Backup e DR
- Backup diário do Postgres (retenção 30 dias).
- Backup do storage (versionamento).
- RPO ≤ 24h, RTO ≤ 4h (fase inicial).

---

## 14. Roadmap

O roadmap registra a intenção de entrega; o andamento está no [status](status.md).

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

- Infra em cloud (fase futura): provedor a definir quando sair do servidor doméstico ([ADR-006](adr/ADR-006-hosting-self-hosted.md)).

Decisões já fechadas ficam com os respectivos donos:

| Decisão | Onde está |
|---|---|
| Back-end em Spring Boot + Spring Modulith (Java) | [ADR-001](adr/ADR-001-monolito-modular.md), [AGENTS.md](../AGENTS.md) §3 |
| Monorepo (repos separados só fariam sentido se os módulos virassem microsserviços com times distintos) | [ADR-002](adr/ADR-002-monorepo.md) |
| Front-end em React 18 + Vite + TypeScript, com shadcn/ui e Framer Motion | [ADR-003](adr/ADR-003-react-frontend.md) |
| Papel único no MVP: o casal como membros do evento, com convite por link | [ADR-010](adr/ADR-010-papel-unico-no-mvp.md) |
| Mensageria: v1 sem broker (eventos síncronos); RabbitMQ quando o envio precisar ser assíncrono | [ADR-009](adr/ADR-009-mensageria-adiada.md) |
| Autenticação própria (Spring Security + JWT access + refresh opaco) | [ADR-005](adr/ADR-005-auth-proprio.md) |
| Hospedagem e PostgreSQL iniciais self-hosted em servidor doméstico, via Docker Compose | [ADR-006](adr/ADR-006-hosting-self-hosted.md) |
| Provedor de e-mail: Resend (free tier 3k/mês, API simples, sem configuração SMTP) | [spec notifications](specs/notifications.md) |
| Build com Maven (já em uso, sem motivo concreto para migrar) | [AGENTS.md](../AGENTS.md) §4 |
| Múltiplos casamentos por conta | [spec events](specs/events.md) |
| Anonimato na reserva de presentes: nome visível ao casal, e-mail oculto até a data do casamento | [spec registry](specs/registry.md) |

---

## 18. Glossário

- **Evento/Casamento**: entidade central que agrupa convidados, orçamento, fornecedores, cronograma.
- **RSVP**: resposta de confirmação de presença.
- **Registry**: lista de desejos/presentes.
- **Owner**: casal dono do evento.
- **Assessor/Planner**: profissional que gerencia o evento.
- **Token público**: link não autenticado para RSVP/lista de desejos.

---

## 19. Estrutura de Pastas

Estrutura do repositório e módulos: [AGENTS.md](../AGENTS.md) §2. Motivo do monorepo: [ADR-002](adr/ADR-002-monorepo.md).

---

## 20. Próximos Passos

Prioridades correntes: [status do projeto](status.md).

---

*Documento sujeito a revisão conforme evolução do produto.*
