package com.auxiliocasamento.events.api;

import java.util.UUID;

/**
 * Evento prestes a ser apagado (spec {@code events.md} §7): publicado na
 * transação da exclusão, antes do {@code DELETE}. Um listener síncrono ainda
 * encontra as linhas que a cascata vai apagar; efeitos fora do banco só depois
 * do commit.
 */
public record EventDeletedEvent(UUID eventId) {
}
