# Spec — Módulo `notifications`

> Pacote: `com.auxiliocasamento.notifications`
> Responsabilidade: fila e envio de notificações (e-mail) a partir de eventos de domínio.

---

## 1. Responsabilidades

- Receber eventos de domínio dos outros módulos e enfileirar notificações.
- Enviar e-mails via Resend (provedor definido).
- Rastrear status de envio (enfileirado / enviado / falhou).
- Fornecer templates de mensagens.

> **Fase 1**: apenas e-mail. WhatsApp e push são fase 2.

---

## 2. Arquitetura de envio

```
Evento de domínio
      │
      ▼
NotificationEventListener
      │
      ▼
NotificationDispatchService
      │  (v1: síncrono via ApplicationEvent; v2: fila RabbitMQ — já previsto na infra)
      ▼
EmailSenderService → Provedor externo
      │
      ▼
Atualiza status em notification_log
```

Na v1, o envio é síncrono via Spring Application Events para simplificar. A migração para RabbitMQ não altera a interface pública do módulo.

---

## 3. Modelo de dados

### Migração: `V12__notifications.sql`

```sql
CREATE TABLE notification_log (
    id              UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    event_id        UUID REFERENCES events(id) ON DELETE SET NULL,
    recipient_id    UUID REFERENCES users(id) ON DELETE SET NULL,
    recipient_email VARCHAR(255) NOT NULL,
    type            VARCHAR(50) NOT NULL,
    subject         VARCHAR(255) NOT NULL,
    status          VARCHAR(20) NOT NULL DEFAULT 'QUEUED',  -- QUEUED | SENT | FAILED
    attempts        INT NOT NULL DEFAULT 0,
    last_error      TEXT,
    sent_at         TIMESTAMPTZ,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_notification_log_recipient ON notification_log(recipient_id);
CREATE INDEX idx_notification_log_status    ON notification_log(status)
    WHERE status = 'QUEUED';
```

> `body_html` não é persistido — gerado em tempo de envio a partir do template para evitar armazenar PII desnecessariamente.

### Tipos de notificação (`NotificationType`)

| Tipo | Gatilho |
|------|---------|
| `WELCOME` | Novo usuário registrado |
| `RSVP_LINK` | Envio manual do link de RSVP pelo casal |
| `RSVP_RECEIVED` | Convidado responde RSVP |
| `COLLABORATOR_INVITED` | Membro adicionado ao evento |
| `BUDGET_ALERT` | Categoria de orçamento ultrapassa o planejado |
| `TASK_DUE_SOON` | Tarefa vence em ≤ 3 dias |
| `VENDOR_CONTRACT_DUE` | Contrato com vencimento em ≤ 7 dias |

---

## 4. Eventos consumidos

| Evento | Publicado por | Notificação gerada |
|--------|--------------|-------------------|
| `UserRegisteredEvent` | `auth` | `WELCOME` ao novo usuário |
| `RsvpLinkRequestedEvent` | `guests` | `RSVP_LINK` ao convidado |
| `RsvpSubmittedEvent` | `guests` | `RSVP_RECEIVED` ao casal |
| `CollaboratorInvitedEvent` | `events` | `COLLABORATOR_INVITED` ao novo membro |
| `BudgetAlertEvent` | `budget` | `BUDGET_ALERT` ao casal |
| `TaskDueSoonEvent` | `tasks` | `TASK_DUE_SOON` ao responsável |
| `ContractDueSoonEvent` | `vendors` | `VENDOR_CONTRACT_DUE` ao casal |

---

## 5. DTOs internos

```java
// Mensagem interna — não exposta na API REST
record NotificationMessage(
    UUID eventId,
    UUID recipientId,
    String recipientEmail,
    NotificationType type,
    Map<String, String> templateVars
) {}
```

---

## 6. Endpoints

Na v1, o módulo **não expõe endpoints REST**. Todas as notificações são disparadas por eventos de domínio.

**Fase 2 (planejado)**:
- `GET /events/:id/notifications` — histórico de notificações enviadas.
- `POST /events/:id/notifications/resend/:logId` — reenvio manual.

---

## 7. Regras de negócio

1. **PII em logs**: nunca logar o corpo completo do e-mail. Registrar apenas `type`, `recipientEmail` mascarado (ex.: `j***@gmail.com`) e `status`.
2. **Retries**: até 3 tentativas com backoff exponencial (1s → 2s → 4s). Após 3 falhas, `status = FAILED`. Registrar `last_error`.
3. **Idempotência**: antes de enfileirar, checar se já existe `notification_log` com mesmo `type` + `recipient_email` + `event_id` em `QUEUED`/`SENT` nos últimos 60 minutos. Ignorar duplicata silenciosamente.
4. **Templates**: HTML gerenciado com Thymeleaf. Um template por `NotificationType` em `src/main/resources/templates/notifications/`.
5. **Provedor de e-mail**: Resend. Abstraído pela interface `EmailSenderService` — a implementação `ResendEmailSenderService` usa a API REST do Resend (HTTP POST com `Authorization: Bearer <RESEND_API_KEY>`). Troca de provedor não muda o restante do módulo.

---

## 8. Configuração (`application.yml`)

```yaml
app:
  notifications:
    email:
      from: noreply@auxiliocasamento.com
      from-name: Auxílio ao Casamento
      provider: resend        # resend (definido); env: RESEND_API_KEY
    retry:
      max-attempts: 3
      initial-delay-ms: 1000
      multiplier: 2.0
    dedup-window-minutes: 60
```

---

## 9. Estrutura de pacotes

```
com.auxiliocasamento.notifications/
  application/
    NotificationEventListener.java
    NotificationDispatchService.java
  domain/
    NotificationLog.java
    NotificationType.java     # enum
    NotificationStatus.java   # enum: QUEUED, SENT, FAILED
  infrastructure/
    NotificationLogRepository.java
    EmailSenderService.java          # interface
    SmtpEmailSenderService.java      # implementação padrão
  dto/
    NotificationMessage.java         # interno
```

Templates Thymeleaf em `src/main/resources/templates/notifications/`:
```
welcome.html
rsvp_link.html
rsvp_received.html
collaborator_invited.html
budget_alert.html
task_due_soon.html
vendor_contract_due.html
```

---

## 10. Dependências inter-módulo

- **Consome eventos de**: `auth`, `guests`, `events`, `budget`, `tasks`, `vendors`.
- **Não publica eventos** nem expõe API pública na v1.
- **Não acessa internals** de outros módulos — recebe apenas os dados embutidos nos eventos.

---

## 11. Testes esperados

| Tipo | Cobertura mínima |
|------|-----------------|
| `NotificationDispatchServiceTest` | Despacho por tipo; idempotência; retry |
| `NotificationEventListenerTest` | Escuta de cada evento e geração correta da mensagem |
| `SmtpEmailSenderServiceTest` | Mock do transport; contagem de tentativas |
| Módulo | `ApplicationModules.verify()` |
