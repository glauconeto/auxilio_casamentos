package com.auxiliocasamento.auth.application;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Resultado de emissão/rotação de refresh token.
 *
 * @param token     valor em texto puro — devolvido uma única vez ao cliente e nunca persistido
 * @param userId    dono do token (o AuthService usa para emitir o access token)
 * @param expiresAt instante de expiração
 */
public record IssuedRefreshToken(
        String token,
        UUID userId,
        OffsetDateTime expiresAt
) {
}
