package com.auxiliocasamento.users.api;

import java.util.UUID;

/**
 * Credenciais de login — projeção de leitura para o módulo {@code auth}.
 *
 * <p>É a <strong>única</strong> forma em que {@code passwordHash} sai do módulo
 * {@code users}, e apenas no fluxo de autenticação (spec {@code users.md} §2):
 * DTOs de perfil nunca o incluem.
 *
 * @param active {@code true} se o {@code status} for {@code ACTIVE} — o {@code auth}
 *               decide a partir daqui, sem conhecer a vocabulário de status do {@code users}
 */
public record UserCredentials(
        UUID id,
        String email,
        String name,
        String passwordHash,
        boolean active
) {
}
