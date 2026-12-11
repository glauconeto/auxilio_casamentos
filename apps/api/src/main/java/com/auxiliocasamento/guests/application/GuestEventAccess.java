package com.auxiliocasamento.guests.application;

import com.auxiliocasamento.events.EventPublicApi;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Autorização das rotas de convidados: exige participação no evento usando apenas
 * a API pública do {@code events} (spec {@code events.md} §9 e guests.md §4).
 *
 * <p>O {@code guests} não lê {@code event_members}; inexistência e não
 * participação têm a mesma resposta 404.
 */
@Component
public class GuestEventAccess {

    private final EventPublicApi eventPublicApi;

    public GuestEventAccess(EventPublicApi eventPublicApi) {
        this.eventPublicApi = eventPublicApi;
    }

    public void requireMember(UUID eventId, UUID userId) {
        if (!eventPublicApi.isMember(eventId, userId)) {
            throw new EventAccessDeniedException();
        }
    }
}
