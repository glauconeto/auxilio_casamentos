package com.auxiliocasamento.events.application;

import com.auxiliocasamento.events.infrastructure.EventRepository;
import com.auxiliocasamento.users.api.EventOwnershipQuery;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Implementa a porta de titularidade declarada pelo {@code users}
 * ({@code users.md} §11; {@code events.md} §9; ADR-008).
 */
@Component
public class EventOwnershipQueryAdapter implements EventOwnershipQuery {

    private final EventRepository eventRepository;

    public EventOwnershipQueryAdapter(EventRepository eventRepository) {
        this.eventRepository = eventRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isOwner(UUID userId) {
        return eventRepository.existsByOwnerId(userId);
    }
}
