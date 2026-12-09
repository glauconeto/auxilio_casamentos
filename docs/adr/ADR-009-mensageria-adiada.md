# ADR-009 — Mensageria adiada: v1 sem broker

**Data**: 2026-12-09
**Status**: Aceito

---

## Contexto

O ADR-004 escolheu o RabbitMQ como broker e já previa que, na v1, o módulo `notifications` operaria com Spring Application Events síncronos. Mesmo assim, o RabbitMQ entrou desde o início no `docker-compose.yml` (com volume e painel de gestão) e no `pom.xml` (`spring-boot-starter-amqp`), sem nenhum código que o use. O custo é concreto: mais um contêiner para subir antes dos testes, mais variáveis obrigatórias no `.env`, mais um healthcheck do qual a `api` depende e mais memória no servidor doméstico (ADR-006).

O Redis, ao contrário, está em uso: guarda os contadores do rate limit por IP (spec `auth` §5, spec `api` §8).

As opções consideradas foram:

1. **Manter o RabbitMQ na infra** até o módulo `notifications` precisar dele.
2. **Retirar o RabbitMQ da infra e do build** até a primeira feature que exigir envio assíncrono.
3. **Retirar também o Redis**, levando o rate limit para a memória ou para o PostgreSQL.

## Decisão

Retirar o RabbitMQ do Compose, do `pom.xml` e da configuração da API (opção 2). A v1 não tem broker: comunicação entre módulos por Spring Application Events.

O RabbitMQ volta quando uma feature precisar desacoplar o envio da transação principal; os motivos da escolha desse broker continuam os do ADR-004. O Redis permanece.

## Motivação

- Infra que nada usa não prova nada nos testes e só atrasa a subida do ambiente.
- A spec `notifications` já define o envio síncrono na v1 e isola o broker atrás de `NotificationDispatchService`: reintroduzir o RabbitMQ não muda a interface pública de nenhum módulo.
- Retirar o Redis mudaria o contrato do rate limit (contagem válida entre instâncias) e exigiria reimplementá-lo; não há ganho que justifique isso agora.

## Consequências

- O Compose sobe `postgres`, `redis` e `api`, na rede padrão do projeto. O Redis roda sem persistência: guarda apenas contadores e cache, nunca fonte da verdade.
- Os testes de integração dependem só de PostgreSQL e Redis.
- A primeira feature que exigir mensageria assíncrona traz de volta o serviço no Compose, o `spring-boot-starter-amqp` e a configuração, e registra a fila e a dead-letter previstas no ADR-004.
- A lista de serviços citada no ADR-006 deixa de incluir o RabbitMQ.
