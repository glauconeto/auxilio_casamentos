package com.auxiliocasamento.shared.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.UUID;

/**
 * Principal do usuário autenticado (spec {@code shared.md} §13).
 *
 * <p>O filtro JWT do {@code auth} preenche o contexto de segurança com este
 * principal; {@code id} é o {@code sub} do access token. Todo módulo obtém o
 * usuário corrente por aqui — o {@code users} não depende do {@code auth}
 * (ADR-007).
 *
 * <p>O papel (RBAC) <strong>não</strong> está aqui: ele pertence ao
 * {@code EventMember} do módulo {@code events}, porque um mesmo usuário pode ter
 * papéis diferentes em eventos distintos.
 */
public record AuthenticatedUser(UUID id) {

    /** Usuário do contexto de segurança; lança {@link IllegalStateException} se não houver autenticação. */
    public static AuthenticatedUser current() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof AuthenticatedUser user)) {
            throw new IllegalStateException("Nenhum usuário autenticado no contexto de segurança");
        }
        return user;
    }

    /** Convenção: {@code UUID currentUser = AuthenticatedUser.currentUserId();} */
    public static UUID currentUserId() {
        return current().id();
    }
}
