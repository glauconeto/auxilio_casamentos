# ADR-006 — Hospedagem inicial self-hosted (servidor doméstico)

**Data**: 2026-12-01
**Status**: Aceito (temporário — reavaliado quando o produto escalar)

---

## Contexto

O produto está em fase inicial de desenvolvimento e validação. É necessário um ambiente de deploy real para testes integrados e demonstrações, mas sem custos de infraestrutura cloud.

As opções consideradas foram:

1. **Cloud gerenciada** (Railway, Render, Fly.io, AWS) — custo mensal mesmo sem usuários reais.
2. **Servidor doméstico self-hosted** — hardware disponível (Acer Aspire 5), sem custo recorrente de infra.

## Decisão

Usar o **servidor doméstico** como infraestrutura inicial para dev, staging e produção preliminar.

## Motivação

- Hardware disponível com capacidade suficiente para a fase inicial sem custo adicional.
- Docker Compose já cobre toda a orquestração necessária (Postgres, Redis, RabbitMQ, API).
- Permite iterar rapidamente sem burocracia de provedor cloud.
- O produto ainda não tem usuários reais que exijam SLA formal.

## Consequências

- **Deploy**: GitHub Actions faz build da imagem Docker e deploy via SSH para o servidor doméstico.
- **Ambientes**: `dev` (máquina local), `staging` e `prod` no servidor doméstico em portas/redes separadas.
- **Limitações conhecidas**:
  - Sem alta disponibilidade (single point of failure).
  - Uptime dependente de conectividade doméstica e energia.
  - Sem escalabilidade horizontal automática.
- **Critérios para migrar para cloud**: chegada de usuários reais com expectativa de disponibilidade, ou necessidade de backups gerenciados e réplicas de leitura.
- **Estratégia de saída**: toda a infra é containerizada com Docker Compose; migrar para cloud é reproduzir o mesmo `docker-compose.yml` num VPS ou converter para Kubernetes (EKS, GKE, etc.) sem mudança no código da aplicação.
