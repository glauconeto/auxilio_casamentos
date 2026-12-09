package com.auxiliocasamento.auth.domain;

/**
 * Papéis do sistema (spec {@code auth.md} §2; ADR-010).
 *
 * <p>No MVP não há papéis intermediários: o casal é membro do evento
 * ({@code OWNER}, vinculado ao {@code EventMember} do módulo {@code events}) e o
 * convidado usa links públicos. A autorização acontece no
 * {@code EventAuthorizationService}, não no payload do JWT.
 */
public enum Role {

    /** Casal — membro do evento; acesso total. */
    OWNER,

    /** Acesso via link público (RSVP, lista de desejos); sem autenticação. */
    GUEST
}
