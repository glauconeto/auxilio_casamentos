package com.auxiliocasamento.users.api;

import java.util.UUID;

/**
 * Porta de titularidade de evento (spec {@code users.md} §11; ADR-008): o
 * {@code users} declara, o {@code events} implementa.
 *
 * <p>Inverte a dependência para o {@code users} não chamar o {@code events}
 * (ciclo entre módulos). Sem implementação registrada, ninguém é titular — a
 * chave estrangeira {@code RESTRICT} cobre a corrida.
 */
public interface EventOwnershipQuery {

    /** true se a pessoa é titular ({@code owner_id}) de algum evento existente. */
    boolean isOwner(UUID userId);
}
