package com.auxiliocasamento.auth.domain;

/**
 * Papéis do sistema (RBAC).
 *
 * <p>O papel efetivo de um usuário é vinculado ao {@code EventMember} (módulo {@code events}),
 * não ao {@code User}: o mesmo usuário pode ser {@code OWNER} em um evento e
 * {@code COLLABORATOR} em outro. Este enum é a fonte única de valores; a verificação
 * de autorização acontece no {@code EventAuthorizationService} (módulo events),
 * e não no payload do JWT — evita tokens grandes e dados obsoletos.
 */
public enum Role {

    /** Casal — dono do evento; acesso total. */
    OWNER,

    /** Assessor/planner contratado; gestão de convidados/evento/fornecedores, leitura de financeiro. */
    ASSESSOR,

    /** Padrinho/madrinha; leitura + confirmação de tarefas atribuídas. */
    COLLABORATOR,

    /** Acesso via link público (RSVP, lista de desejos); normalmente sem autenticação. */
    GUEST,

    /** Fornecedor; visualização dos próprios contratos/pagamentos. */
    VENDOR
}
