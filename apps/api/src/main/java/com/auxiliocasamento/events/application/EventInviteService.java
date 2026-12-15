package com.auxiliocasamento.events.application;

import com.auxiliocasamento.events.domain.Event;
import com.auxiliocasamento.events.domain.EventInvite;
import com.auxiliocasamento.events.domain.EventMember;
import com.auxiliocasamento.events.domain.EventRole;
import com.auxiliocasamento.events.dto.EventInviteResponse;
import com.auxiliocasamento.events.dto.EventResponse;
import com.auxiliocasamento.events.dto.InvitePreviewResponse;
import com.auxiliocasamento.events.infrastructure.EventInviteRepository;
import com.auxiliocasamento.events.infrastructure.EventMemberRepository;
import com.auxiliocasamento.events.infrastructure.EventRepository;
import com.auxiliocasamento.users.api.UserProfile;
import com.auxiliocasamento.users.api.UserPublicApi;
import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Convite por link (spec {@code events.md} §4 e §5, regras 6 e 8; ADR-010):
 * no máximo um pendente por evento, uso único, com prazo e aceite.
 */
@Service
public class EventInviteService {

    /** Limite de membros por evento: o casal (ADR-010). */
    static final int MAX_MEMBERS = 2;

    private final EventInviteRepository inviteRepository;
    private final EventMemberRepository memberRepository;
    private final EventRepository eventRepository;
    private final EventAuthorizationService authorization;
    private final EventService eventService;
    private final UserPublicApi users;
    private final Clock clock;
    private final Duration ttl;

    public EventInviteService(
            EventInviteRepository inviteRepository,
            EventMemberRepository memberRepository,
            EventRepository eventRepository,
            EventAuthorizationService authorization,
            EventService eventService,
            UserPublicApi users,
            Clock clock,
            @Value("${app.events.invite-ttl-days:7}") long ttlDays) {
        this.inviteRepository = inviteRepository;
        this.memberRepository = memberRepository;
        this.eventRepository = eventRepository;
        this.authorization = authorization;
        this.eventService = eventService;
        this.users = users;
        this.clock = clock;
        this.ttl = Duration.ofDays(ttlDays);
    }

    /** Gera o convite, substituindo o pendente; evento com dois membros → 409 {@code EVENT_FULL}. */
    @Transactional
    public EventInviteResponse create(UUID eventId, UUID userId) {
        authorization.requireMember(eventId, userId);
        lockEvent(eventId);
        if (memberRepository.countByEventId(eventId) >= MAX_MEMBERS) {
            throw new EventFullException();
        }
        inviteRepository.deleteByEventId(eventId);

        String token = InviteTokens.newToken();
        EventInvite invite = new EventInvite(
                eventId,
                InviteTokens.hash(token),
                userId,
                OffsetDateTime.now(clock).plus(ttl));
        inviteRepository.saveAndFlush(invite);
        return new EventInviteResponse(token, invite.getExpiresAt().toInstant());
    }

    /** Remove o convite pendente, se houver. */
    @Transactional
    public void revoke(UUID eventId, UUID userId) {
        authorization.requireMember(eventId, userId);
        inviteRepository.deleteByEventId(eventId);
    }

    /** Prévia: título, data e quem convidou; não altera nada. */
    @Transactional(readOnly = true)
    public InvitePreviewResponse preview(String token) {
        EventInvite invite = findValid(token);
        Event event = eventService.load(invite.getEventId());
        String invitedBy = users.findProfiles(List.of(invite.getCreatedBy())).stream()
                .map(UserProfile::name)
                .findFirst()
                .orElseThrow(InviteNotFoundException::new);
        return new InvitePreviewResponse(
                event.getTitle(),
                event.getWeddingDate(),
                invitedBy,
                invite.getExpiresAt().toInstant());
    }

    /**
     * Aceite: a pessoa vira membro {@code OWNER} sem ser titular e o convite é
     * consumido. Quem já é membro recebe 409 {@code ALREADY_MEMBER} e o convite
     * continua valendo. Access token de conta que não existe mais responde 401
     * {@code INVALID_TOKEN}, sem consumir o convite.
     */
    @Transactional
    public EventResponse accept(String token, UUID userId) {
        // access token ainda válido de conta já removida: sem a conta, a participação violaria
        // a chave estrangeira de event_members
        if (users.findProfiles(List.of(userId)).isEmpty()) {
            throw new InvalidTokenException();
        }
        UUID eventId = findValid(token).getEventId();
        Event event = lockEvent(eventId);
        // relê depois do bloqueio: o convite pode ter sido revogado ou consumido
        EventInvite invite = findValid(token);

        if (memberRepository.existsByEventIdAndUserId(eventId, userId)) {
            throw new AlreadyMemberException();
        }
        if (memberRepository.countByEventId(eventId) >= MAX_MEMBERS) {
            throw new EventFullException();
        }
        memberRepository.save(new EventMember(eventId, userId, EventRole.OWNER));
        inviteRepository.delete(invite);
        inviteRepository.flush();
        return eventService.toResponse(event);
    }

    private EventInvite findValid(String token) {
        return inviteRepository
                .findByTokenHash(InviteTokens.hash(token))
                .filter(invite -> invite.getExpiresAt().isAfter(OffsetDateTime.now(clock)))
                .orElseThrow(InviteNotFoundException::new);
    }

    private Event lockEvent(UUID eventId) {
        return eventRepository.findByIdForUpdate(eventId).orElseThrow(EventNotFoundException::new);
    }
}
