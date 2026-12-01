package com.auxiliocasamento.auth.dto;

/**
 * Resposta padrão de todos os endpoints de autenticação.
 *
 * @param accessToken  JWT HS256 de curta duração (15 min)
 * @param refreshToken token opaco de 7 dias, rotacionado a cada uso
 * @param expiresIn    segundos até o access token expirar
 * @param user         resumo do usuário autenticado
 */
public record AuthResponse(
        String accessToken,
        String refreshToken,
        long expiresIn,
        UserSummaryResponse user
) {
}
