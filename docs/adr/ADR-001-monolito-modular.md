# ADR-001 — Monólito modular com Spring Modulith

**Data**: 2026-11-27
**Status**: Aceito

---

## Contexto

O sistema precisa coordenar dez domínios distintos (auth, users, events, guests, registry, vendors, budget, tasks, notifications, shared). A equipe é pequena (dois desenvolvedores), o produto ainda está sendo validado e os domínios têm fronteiras que podem evoluir.

As opções consideradas foram:

1. **Monólito tradicional** — único pacote, sem fronteiras de módulo explícitas.
2. **Monólito modular com Spring Modulith** — módulos isolados por pacote, comunicação via eventos de domínio, fronteiras verificadas por testes.
3. **Microsserviços desde o início** — um processo por domínio, comunicação via HTTP ou fila.

## Decisão

Adotar o **monólito modular com Spring Modulith**.

## Motivação

- Times pequenos em produtos não validados pagam um custo operacional desproporcional com microsserviços (múltiplos deploys, tracing distribuído obrigatório, coordenação de transações distribuídas).
- Spring Modulith impõe a disciplina de fronteiras de módulo (sem acesso a internals, comunicação via eventos) sem a complexidade de processos separados. `ApplicationModules.verify()` falha o build se algum módulo violar as fronteiras.
- A extração de um módulo para microsserviço no futuro é cirúrgica: a fronteira já existe, basta trocar a chamada in-process por HTTP ou mensagem.
- Um único artefato para fazer deploy simplifica o pipeline de CI/CD inicial.

## Consequências

- Cada módulo é um pacote direto de `com.auxiliocasamento`: `auth`, `users`, `events`, `guests`, `registry`, `vendors`, `budget`, `tasks`, `notifications`, `shared`.
- Módulos expõem apenas interfaces públicas; outros módulos nunca importam classes internas.
- Comunicação entre módulos: chamadas de serviço via interface pública (síncrono) ou `ApplicationEventPublisher` (assíncrono, transacional).
- Se um módulo crescer demais ou precisar de escala independente, pode ser extraído sem mudança de contrato.
