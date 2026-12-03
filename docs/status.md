# Estado do projeto

> Atualizado em: 2026-12-03  
> Este documento é o ponto de entrada para retomar o trabalho. Ele resume o estado conhecido e aponta para as fontes detalhadas; não substitui as specs, ADRs nem o código.

## Como interpretar este status

- **Implementado**: há código no repositório que atende ao escopo descrito; isso não afirma que todos os cenários foram validados neste momento.
- **Em andamento**: há trabalho iniciado, mas a entrega ainda não está completa.
- **Planejado**: está documentado como intenção, sem implementação identificada.
- Quando houver divergência, use o código e os testes para comportamento existente, as specs para comportamento esperado e os ADRs para decisões arquiteturais. Registre a divergência para resolvê-la.

## Visão geral

- **Fase 0 — Fundação: concluída.** Documentação inicial, specs, ADRs e infraestrutura local estão no repositório.
- **Fase 1 — Backend: em andamento.** Os módulos `users` e `auth` têm implementação e testes. `auth` já cobre registro, login, refresh, logout, `/auth/me`, proteção JWT e rate limiting; `users` persiste usuários e expõe APIs internas consumidas por `auth`.
- **Frontend: planejado.** A documentação descreve a stack React, mas não há aplicação em `apps/web` identificada na estrutura atual.
- **Demais módulos de produto** (`events`, `guests`, `registry`, `vendors`, `budget`, `tasks`, `notifications`): specs existentes; implementação ainda não identificada.

## Estado por área

| Área | Estado | Evidência / referência |
|---|---|---|
| Fundação e infraestrutura local | Implementado | [README](../README.md), [ADR-002 monorepo](adr/ADR-002-monorepo.md), [Compose](../infra/compose/README.md) |
| `users` | Implementado parcialmente: persistência e integração com `auth`; perfil e demais operações previstas ainda pendentes | [Spec users](specs/users.md), `apps/api/src/main/java/com/auxiliocasamento/users/` |
| `auth` | Implementado: registro, login, refresh, logout, `/auth/me`, filtro JWT, rate limiting e testes descritos na spec | [Spec auth](specs/auth.md), `apps/api/src/main/java/com/auxiliocasamento/auth/` |
| `shared` | Implementado parcialmente: envelope/tratamento de erros e utilitários descritos na spec; conferir itens pendentes antes de consumir | [Spec shared](specs/shared.md), `apps/api/src/main/java/com/auxiliocasamento/shared/` |
| API e contrato REST | Convenções definidas; endpoints de `auth` implementados | [Spec API](specs/api.md), [Spec auth](specs/auth.md) |
| `events`, `guests`, `registry`, `vendors`, `budget`, `tasks`, `notifications` | Planejado | Specs em [docs/specs](specs/) |
| Frontend web | Planejado | [Spec frontend](specs/frontend.md) |

## Próximos passos sugeridos

1. Implementar leitura e atualização do próprio perfil autenticado, incluindo `avatarUrl` e migração se necessária. O contrato de PATCH está definido no [plano da feature](features/users-profile.md) e na [spec de users](specs/users.md).
2. Cobrir regras e contrato HTTP com testes unitários e de integração conforme o [guia de testes](guides/testing.md).
3. Depois dessa fatia, decidir entre perfil público de colaboradores e exclusão de conta. A exclusão depende da política de ownership que será definida pelo módulo `events`.

## Fontes principais

- Produto, requisitos e roadmap: [DOCUMENTACAO.md](DOCUMENTACAO.md)
- Comportamento por módulo: [docs/specs](specs/)
- Plano e critérios da próxima entrega: [docs/features](features/)
- Fluxo de testes: [guia de testes](guides/testing.md)
- Como consultar e manter o second brain: [fluxo do second brain](guides/second-brain.md)
- Decisões arquiteturais: [docs/adr](adr/)
- Convenções de implementação e execução: [AGENTS.md](../AGENTS.md) e [README.md](../README.md)

## Como manter atualizado

- Atualize este arquivo quando uma entrega mudar de estado, surgir um bloqueio ou a próxima prioridade mudar.
- Mantenha detalhes de comportamento na spec do módulo e decisões com impacto arquitetural em um ADR; evite duplicá-los aqui.
- Ao registrar progresso, indique links para evidências no código, testes, migrações ou documentação.
- Não marque uma área como concluída apenas porque o código compila: confira os critérios de aceite e a cobertura de testes relevante.
