# ADR-008 — Exclusão de conta e posse de evento

**Data**: 2026-12-03
**Status**: Aceito

---

## Contexto

A pessoa titular dos dados pode excluir a própria conta (LGPD). Um evento, porém, pode ser conduzido por mais de uma pessoa, e a posse aparece em dois lugares do modelo: a coluna `events.owner_id` e o papel `OWNER` em `event_members`. Faltava dizer o que acontece com os eventos de quem exclui a conta e qual das duas informações vale. O esquema inicial declara `events.owner_id` com `ON DELETE CASCADE`: excluir a conta apagaria o casamento inteiro, inclusive o trabalho de outros donos e colaboradores.

As opções consideradas para a exclusão de conta foram:

1. **Remoção real, bloqueada pelo banco** enquanto a pessoa for titular de evento (`ON DELETE RESTRICT`).
2. **Exclusão lógica com anonimização** (`status = DELETED`), mantendo eventos e referências.
3. **Remoção real mantendo a cascata** sobre os eventos.

As opções consideradas para a posse do evento foram:

1. **Vários `OWNER` em `event_members`**, com `owner_id` como titular principal.
2. **Um único `OWNER`**, sempre igual a `owner_id`.
3. **Somente `event_members`**, sem a coluna `owner_id`.

## Decisão

- A exclusão de conta é **remoção real** da linha do usuário.
- O banco a bloqueia, por chave estrangeira `RESTRICT` em `events.owner_id`, **enquanto a pessoa for titular de algum evento**. Antes é preciso transferir a titularidade ou apagar o evento.
- O módulo `users` **declara uma interface (porta)** para consultar essa condição, e o módulo `events` a implementa. O `users` não chama o `events`, pois isso criaria um ciclo entre módulos.
- Um evento admite **vários `OWNER` em `event_members`**, que é a fonte da autorização.
- `events.owner_id` é o **titular principal** e deve sempre ser um membro `OWNER`; a transferência de titularidade atualiza os dois.
- O conceito de "evento ativo" deixa de existir: para o bloqueio vale qualquer evento existente.

## Motivação

- A remoção real atende ao direito de exclusão sem manter uma conta anonimizada no banco.
- O banco passa a impedir a perda acidental de um evento, mesmo que uma verificação na aplicação falhe.
- Não é preciso criar um conceito de arquivamento de evento.
- Vários `OWNER` refletem o casal; o titular principal dá ao banco um vínculo único para proteger.
- A porta inverte a dependência e preserva as fronteiras verificadas pelo Spring Modulith.

## Consequências

- A chave estrangeira `events.owner_id` precisa passar de `CASCADE` para `RESTRICT` por uma nova migração.
- A exclusão de conta depende de existirem meios de transferir a titularidade e de apagar um evento.
- Havendo outros membros `OWNER`, o titular ainda precisa transferir a titularidade antes de excluir a conta.
- A regra de que o titular é sempre membro `OWNER` não é garantida pela chave estrangeira; cabe à aplicação.
- As linhas ligadas à conta são tratadas pelas chaves estrangeiras (os refresh tokens e as participações em eventos saem em cascata). Eventos entre módulos cuidam apenas de efeitos que o banco não resolve, como a anonimização de `recipient_email` no histórico de notificações; o evento precisa ser tratado antes do `DELETE` ou carregar o necessário.
- O valor de status `DELETED` perde utilidade com a remoção real. Ele não é removido por esta decisão e deve ser reavaliado na revisão do módulo `users`.
