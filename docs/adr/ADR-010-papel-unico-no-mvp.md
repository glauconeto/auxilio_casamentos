# ADR-010 — Papel único no MVP: o casal como membros do evento

**Data**: 2026-12-09
**Status**: Aceito

---

## Contexto

As specs previam quatro papéis por evento (`OWNER`, `ASSESSOR`, `COLLABORATOR` e `VENDOR`), com hierarquia e permissões diferentes em cada módulo (convidados, orçamento, tarefas, lista de presentes). O MVP atende o casal; os convidados usam apenas os links públicos de RSVP e de lista de presentes, que não dependem de conta nem de participação no evento. Assessor, padrinhos e fornecedores não têm fluxo próprio no MVP.

Manter os papéis custa: cada rota precisa de papel mínimo e de testes para cada papel, e o convite precisa escolher papel. O convite previsto, por e-mail de conta existente, também é arriscado: com acesso amplo, um e-mail digitado errado dá a um estranho os dados pessoais dos convidados e o financeiro, e a rota revela se um e-mail tem conta.

As opções consideradas foram:

1. **Manter os quatro papéis** e implementá-los aos poucos.
2. **Papel único `OWNER`**, no máximo dois membros (o casal), com convite por link e aceite.
3. **Remover a participação**: só o titular acessa o evento.

## Decisão

Adotar a opção 2. Membro do evento é alguém do casal, com o papel `OWNER`; um evento tem no máximo dois membros. Todo membro lê e altera o evento e seus subitens; apagar o evento é exclusivo do titular (`owner_id`). A outra pessoa entra por um link de convite autenticado, de uso único e com prazo, que ela precisa aceitar. Cada membro só pode sair do evento por conta própria; ao sair, o titular passa a titularidade ao outro membro.

A coluna `event_members.role` permanece, com `OWNER` como único valor aceito pelo banco, para que papéis possam voltar sem refazer o modelo. A titularidade e a exclusão de conta seguem o ADR-008.

## Motivação

- O MVP não tem usuários para os papéis intermediários; implementá-los agora multiplica regras e testes sem uso real.
- O aceite do convite impede que um erro de digitação dê acesso a um estranho, dispensa envio de e-mail e não revela quais e-mails têm conta.
- O limite de dois membros mantém o significado de "casal" e torna simples a passagem da titularidade.
- Restringir a exclusão do evento ao titular protege a única ação irreversível entre duas pessoas com acesso igual.
- A opção 3 impediria o casal de organizar o casamento junto.

## Consequências

- As specs de `events`, `auth`, `guests`, `budget`, `tasks` e `registry` exigem "membro do evento" onde pediam papel mínimo; o 403 `INSUFFICIENT_ROLE` deixa de existir.
- O `notifications` não tem evento de convite de colaborador.
- Assessor, padrinhos e fornecedores com acesso próprio voltam por um ADR novo, que reintroduz papéis e decide o limite de membros.
