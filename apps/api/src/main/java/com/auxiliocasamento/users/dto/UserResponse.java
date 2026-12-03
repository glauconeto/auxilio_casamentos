package com.auxiliocasamento.users.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * Perfil do usuário (spec {@code users.md} §3).
 *
 * <p>Sete campos, sempre os mesmos em {@code GET} e {@code PATCH} de
 * {@code /users/me}. {@code avatarUrl} está sempre presente (null quando não há
 * avatar) e {@code createdAt} sai em ISO-8601 UTC. {@code status} e
 * {@code emailVerified} são somente leitura; {@code passwordHash} nunca
 * aparece aqui.
 */
public record UserResponse(
        UUID id,
        String email,
        String name,
        String status,
        boolean emailVerified,
        String avatarUrl,
        Instant createdAt
) {
}
