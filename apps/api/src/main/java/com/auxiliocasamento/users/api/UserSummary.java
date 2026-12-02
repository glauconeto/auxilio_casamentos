package com.auxiliocasamento.users.api;

import java.util.UUID;

/** Resumo do usuário (identidade) para o módulo {@code auth} — /auth/me e refresh. */
public record UserSummary(
        UUID id,
        String email,
        String name
) {
}
