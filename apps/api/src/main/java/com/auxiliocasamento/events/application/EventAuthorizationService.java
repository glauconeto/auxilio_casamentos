package com.auxiliocasamento.events.application;

import com.auxiliocasamento.events.domain.EventMember;
import com.auxiliocasamento.events.infrastructure.EventMemberRepository;
import com.auxiliocasamento.events.infrastructure.EventRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Autorização no contexto de um evento (spec {@code events.md} §6): todo membro
 * tem o mesmo acesso; rotas de titular exigem também {@code owner_id}.
 */
@Service
public class EventAuthorizationService {

    private final EventMemberRepository memberRepository;
    private final EventRepository eventRepository;

    public EventAuthorizationService(EventMemberRepository memberRepository, EventRepository eventRepository) {
        this.memberRepository = memberRepository;
        this.eventRepository = eventRepository;
    }

    /**
     * Exige participação no evento.
     *
     * @throws EventNotFoundException evento inexistente ou pessoa não membro (404)
     */
    @Transactional(readOnly = true)
    public EventMember requireMember(UUID eventId, UUID userId) {
        return memberRepository.findByEventIdAndUserId(eventId, userId)
                .orElseThrow(EventNotFoundException::new);
    }

    /**
     * Exige participação e titularidade.
     *
     * @throws EventNotFoundException evento inexistente ou pessoa não membro (404)
     * @throws NotEventOwnerException membro que não é titular (403)
     */
    @Transactional(readOnly = true)
    public void requireOwner(UUID eventId, UUID userId) {
        requireMember(eventId, userId);
        boolean owner = eventRepository.findById(eventId)
                .map(event -> event.getOwnerId().equals(userId))
                .orElseThrow(EventNotFoundException::new);
        if (!owner) {
            throw new NotEventOwnerException();
        }
    }
}
