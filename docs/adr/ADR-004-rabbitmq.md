# ADR-004 — RabbitMQ como broker de mensageria

**Data**: 2026-12-01
**Status**: Substituído por ADR-009

---

## Contexto

O sistema precisa de comunicação assíncrona entre módulos, principalmente para o módulo `notifications` consumir eventos de domínio (RSVP respondido, alerta de orçamento, tarefa vencendo) sem que o módulo produtor precise conhecer ou aguardar o envio do e-mail.

As opções consideradas foram:

1. **Spring Application Events (síncrono)** — zero infraestrutura adicional, mas o envio de e-mail fica no mesmo thread da transação.
2. **Redis Streams / Redis Pub-Sub** — aproveita o Redis já presente na infra, mas sem dead-letter queue nativa e durabilidade limitada.
3. **RabbitMQ** — broker de mensageria dedicado com filas persistentes, dead-letter queue, retry com backoff e suporte a múltiplos consumers.

## Decisão

Adotar **RabbitMQ** como broker de mensageria assíncrona.

Na **v1**, o módulo `notifications` pode operar com Spring Application Events síncronos para simplificar o desenvolvimento inicial. RabbitMQ entra quando o envio de e-mail precisar ser desacoplado da transação principal.

## Motivação

- **Dead-letter queue**: e-mails que falham após N tentativas vão para uma fila separada, auditável e reprocessável manualmente — crítico para não perder confirmações de RSVP.
- **Durabilidade**: mensagens persistidas em disco; reinicialização do servidor não perde eventos pendentes.
- **Múltiplos consumers**: quando o sistema crescer, múltiplos workers de notificação podem consumir a fila em paralelo sem coordenação manual.
- **Desacoplamento real**: o módulo `guests` publica `RsvpSubmittedEvent` e segue em frente; o `notifications` consome no seu próprio ritmo.
- RabbitMQ já está configurado no `docker-compose.yml` e no `pom.xml` (`spring-boot-starter-amqp`).
- Redis Streams foi descartado por exigir implementação manual de dead-letter e retry, e por misturar responsabilidades de cache e mensageria no mesmo serviço.

## Consequências

- RabbitMQ roda como container no servidor doméstico (já presente no `docker-compose.yml`).
- Exchanges e filas configuradas via `RabbitMQ auto-configuration` do Spring AMQP ou declaração programática em `@Configuration`.
- Fila principal: `notifications.queue`. Dead-letter: `notifications.dlq`.
- Monitoramento via RabbitMQ Management UI (porta 15672).
- O módulo `notifications` abstrai o broker atrás de `NotificationDispatchService` — trocar de broker não afeta os listeners de eventos dos outros módulos.
