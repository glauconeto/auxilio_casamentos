package com.auxiliocasamento.events.api;

import java.util.UUID;

/** Evento criado (spec {@code events.md} §7); consumido no futuro pelo {@code budget}. */
public record EventCreatedEvent(UUID eventId, UUID ownerId) {
}
