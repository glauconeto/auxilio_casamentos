package com.auxiliocasamento.events.application;

import com.auxiliocasamento.events.EventPublicApi;
import com.auxiliocasamento.events.infrastructure.EventMemberRepository;
import com.auxiliocasamento.events.infrastructure.EventRepository;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Implementação da API pública do {@code events} (spec {@code events.md} §9). */
@Component
public class EventPublicApiImpl implements EventPublicApi {

    private final EventMemberRepository memberRepository;
    private final EventRepository eventRepository;

    public EventPublicApiImpl(EventMemberRepository memberRepository, EventRepository eventRepository) {
        this.memberRepository = memberRepository;
        this.eventRepository = eventRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isMember(UUID eventId, UUID userId) {
        return memberRepository.findByEventIdAndUserId(eventId, userId).isPresent();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<LocalDate> getWeddingDate(UUID eventId) {
        return eventRepository.findById(eventId).map(event -> event.getWeddingDate());
    }
}
