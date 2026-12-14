package com.auxiliocasamento.events;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

/**
 * API pública do {@code events} para os demais módulos (spec {@code events.md} §9).
 *
 * <p>Expõe apenas a participação no evento e a data do casamento: a autorização
 * continua com dono no {@code events}, e nenhum módulo de negócio precisa ler
 * {@code event_members} diretamente.
 */
public interface EventPublicApi {

    /** true se a pessoa é membro do evento (independentemente da titularidade). */
    boolean isMember(UUID eventId, UUID userId);

    /** Data do casamento, quando cadastrada. */
    Optional<LocalDate> getWeddingDate(UUID eventId);
}
