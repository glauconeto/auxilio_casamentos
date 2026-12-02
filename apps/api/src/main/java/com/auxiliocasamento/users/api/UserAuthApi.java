package com.auxiliocasamento.users.api;

import java.util.Optional;
import java.util.UUID;

/**
 * API pública do módulo {@code users} para o módulo {@code auth} (login,
 * registro e /auth/me — spec {@code auth.md} §11).
 *
 * <p>O {@code auth} não acessa {@code users/domain}: toda leitura de
 * credenciais/identidade passa por aqui. Chamadas recebem o e-mail já
 * normalizado (minúsculo, aparado) pelo chamador.
 *
 * <p>Futura API de apresentação (nome/avatar para {@code events}/{@code tasks})
 * será uma interface separada — ver spec {@code users.md} §11.
 */
public interface UserAuthApi {

    /** true se já existe conta com este e-mail (pré-checagem do registro). */
    boolean existsByEmail(String email);

    /** Credenciais para autenticação; vazio se não houver conta. */
    Optional<UserCredentials> findByEmail(String email);

    /** Identidade do usuário por id; vazio se a conta não existir mais. */
    Optional<UserSummary> findById(UUID id);
}
