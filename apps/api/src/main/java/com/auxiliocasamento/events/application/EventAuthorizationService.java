package com.auxiliocasamento.events.application;

import com.auxiliocasamento.events.domain.EventMember;
import com.auxiliocasamento.events.domain.EventRole;
import com.auxiliocasamento.events.infrastructure.EventMemberRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Autorização por papel no contexto de um evento (spec {@code events.md} §6),
 * a partir de {@code event_members}.
 */
@Service
public class EventAuthorizationService {

    private final EventMemberRepository memberRepository;

    public EventAuthorizationService(EventMemberRepository memberRepository) {
        this.memberRepository = memberRepository;
    }

    /**
     * Exige que a pessoa seja membro com papel que alcance {@code minimum}.
     *
     * @throws EventNotFoundException     evento inexistente ou pessoa não membro (404)
     * @throws InsufficientRoleException  membro com papel insuficiente (403)
     */
    @Transactional(readOnly = true)
    public EventRole requireRole(UUID eventId, UUID userId, EventRole minimum) {
        EventRole role = memberRepository.findByEventIdAndUserId(eventId, userId)
                .map(EventMember::getRole)
                .orElseThrow(EventNotFoundException::new);
        if (!role.satisfies(minimum)) {
            throw new InsufficientRoleException();
        }
        return role;
    }
}
