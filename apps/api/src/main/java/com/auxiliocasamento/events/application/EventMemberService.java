package com.auxiliocasamento.events.application;

import com.auxiliocasamento.events.domain.Event;
import com.auxiliocasamento.events.domain.EventMember;
import com.auxiliocasamento.events.dto.EventMemberResponse;
import com.auxiliocasamento.events.infrastructure.EventMemberRepository;
import com.auxiliocasamento.events.infrastructure.EventRepository;
import com.auxiliocasamento.users.api.UserProfile;
import com.auxiliocasamento.users.api.UserPublicApi;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Membros do evento (spec {@code events.md} §4 e §5, regras 2 e 8): listagem e
 * saída do próprio evento, com passagem da titularidade.
 */
@Service
public class EventMemberService {

    private final EventMemberRepository memberRepository;
    private final EventRepository eventRepository;
    private final EventAuthorizationService authorization;
    private final UserPublicApi users;

    public EventMemberService(
            EventMemberRepository memberRepository,
            EventRepository eventRepository,
            EventAuthorizationService authorization,
            UserPublicApi users) {
        this.memberRepository = memberRepository;
        this.eventRepository = eventRepository;
        this.authorization = authorization;
        this.users = users;
    }

    /** Membros em ordem de entrada, com nome e avatar do {@code users}. */
    @Transactional(readOnly = true)
    public List<EventMemberResponse> list(UUID eventId, UUID userId) {
        authorization.requireMember(eventId, userId);
        UUID ownerId = eventRepository
                .findById(eventId)
                .orElseThrow(EventNotFoundException::new)
                .getOwnerId();
        List<EventMember> members = memberRepository.findByEventIdOrderByJoinedAtAscIdAsc(eventId);
        Map<UUID, UserProfile> profiles =
                users.findProfiles(members.stream().map(EventMember::getUserId).toList()).stream()
                        .collect(Collectors.toMap(UserProfile::id, Function.identity()));
        return members.stream()
                .filter(member -> profiles.containsKey(member.getUserId()))
                .map(member -> {
                    UserProfile profile = profiles.get(member.getUserId());
                    return new EventMemberResponse(
                            member.getUserId(),
                            profile.name(),
                            profile.avatarUrl(),
                            member.getUserId().equals(ownerId),
                            member.getJoinedAt().toInstant());
                })
                .toList();
    }

    /**
     * Sai do evento. Se quem sai é o titular, {@code owner_id} passa ao outro
     * membro na mesma transação; o membro único recebe 409 {@code LAST_MEMBER}.
     */
    @Transactional
    public void leave(UUID eventId, UUID userId) {
        EventMember membership = authorization.requireMember(eventId, userId);
        Event event = eventRepository.findByIdForUpdate(eventId).orElseThrow(EventNotFoundException::new);
        List<EventMember> members = memberRepository.findByEventIdOrderByJoinedAtAscIdAsc(eventId);
        if (members.size() <= 1) {
            throw new LastMemberException();
        }
        if (event.getOwnerId().equals(userId)) {
            UUID successor = members.stream()
                    .map(EventMember::getUserId)
                    .filter(id -> !id.equals(userId))
                    .findFirst()
                    .orElseThrow(LastMemberException::new);
            event.setOwnerId(successor);
        }
        memberRepository.delete(membership);
        memberRepository.flush();
    }
}
