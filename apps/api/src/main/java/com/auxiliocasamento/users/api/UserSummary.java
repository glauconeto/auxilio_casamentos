package com.auxiliocasamento.users.api;

import java.util.UUID;

/**
 * Resumo do usuário (identidade) para o módulo {@code auth} — /auth/me e refresh
 * (spec {@code users.md} §11). {@code active} é verdadeiro somente com status
 * {@code ACTIVE}; sem hash de senha.
 */
public record UserSummary(
        UUID id,
        String email,
        String name,
        boolean active
) {
}
