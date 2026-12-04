package com.auxiliocasamento.users.api;

import java.util.UUID;

/**
 * Evento de domínio: a conta foi excluída (spec {@code users.md} §7).
 *
 * <p>Publicado pelo {@code users} na mesma transação da exclusão, antes do
 * {@code DELETE} da linha: o {@code notifications} precisa anonimizar o
 * {@code recipient_email} do histórico enquanto o vínculo {@code recipient_id}
 * ainda existe. Como não carrega segredo, pode usar publicação persistida
 * ({@code shared.md} §12).
 *
 * @param userId identificador da conta removida
 */
public record UserDeletedEvent(UUID userId) {
}
