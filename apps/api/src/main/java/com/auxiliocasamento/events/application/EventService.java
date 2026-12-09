package com.auxiliocasamento.events.application;

import com.auxiliocasamento.events.api.EventCreatedEvent;
import com.auxiliocasamento.events.api.EventDeletedEvent;
import com.auxiliocasamento.events.domain.Event;
import com.auxiliocasamento.events.domain.EventMember;
import com.auxiliocasamento.events.domain.EventRole;
import com.auxiliocasamento.events.dto.CreateEventRequest;
import com.auxiliocasamento.events.dto.EventResponse;
import com.auxiliocasamento.events.dto.UpdateEventRequest;
import com.auxiliocasamento.events.infrastructure.EventMemberRepository;
import com.auxiliocasamento.events.infrastructure.EventRepository;
import com.auxiliocasamento.shared.api.PageQuery;
import com.auxiliocasamento.shared.dto.PageResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Criação e gestão do evento (spec {@code events.md} §4 e §5).
 *
 * <p>Toda rota com {@code id} passa antes pelo {@link EventAuthorizationService}:
 * não-membro recebe 404, papel insuficiente 403.
 */
@Service
public class EventService {

    private final EventRepository eventRepository;
    private final EventMemberRepository memberRepository;
    private final EventAuthorizationService authorization;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;
    private final ZoneId zone;

    public EventService(EventRepository eventRepository,
                        EventMemberRepository memberRepository,
                        EventAuthorizationService authorization,
                        ApplicationEventPublisher eventPublisher,
                        Clock clock,
                        @Value("${app.events.time-zone:America/Sao_Paulo}") String timeZone) {
        this.eventRepository = eventRepository;
        this.memberRepository = memberRepository;
        this.authorization = authorization;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
        this.zone = ZoneId.of(timeZone);
    }

    /**
     * Cria o evento; a pessoa do token vira titular e membro {@code OWNER} na
     * mesma transação (regra 1). Conta inexistente viola as chaves estrangeiras
     * e responde 401 {@code INVALID_TOKEN}.
     */
    @Transactional
    public EventResponse create(UUID userId, CreateEventRequest request) {
        Event event = new Event(userId, request.title(), request.description(), request.weddingDate());
        try {
            eventRepository.saveAndFlush(event);
            memberRepository.saveAndFlush(new EventMember(event.getId(), userId, EventRole.OWNER));
        } catch (DataIntegrityViolationException e) {
            throw new InvalidTokenException();
        }
        eventPublisher.publishEvent(new EventCreatedEvent(event.getId(), userId));
        return toResponse(event);
    }

    /** Eventos de que a pessoa é membro, em qualquer papel. */
    @Transactional(readOnly = true)
    public PageResponse<EventResponse> list(UUID userId, PageQuery query) {
        return PageResponse.of(eventRepository.findAllByMember(userId, query.toPageable()).map(this::toResponse));
    }

    @Transactional(readOnly = true)
    public EventResponse get(UUID eventId, UUID userId) {
        authorization.requireRole(eventId, userId, EventRole.COLLABORATOR);
        return toResponse(load(eventId));
    }

    /**
     * Campo ausente preserva; {@code null} em {@code description} ou
     * {@code weddingDate} remove. Sem mudança não há {@code UPDATE}, e
     * {@code updated_at} não avança.
     */
    @Transactional
    public EventResponse update(UUID eventId, UUID userId, UpdateEventRequest request) {
        authorization.requireRole(eventId, userId, EventRole.OWNER);
        Event event = load(eventId);

        if (request.isTitleSet() && !request.getTitle().equals(event.getTitle())) {
            event.setTitle(request.getTitle());
        }
        if (request.isDescriptionSet() && !Objects.equals(request.getDescription(), event.getDescription())) {
            event.setDescription(request.getDescription());
        }
        if (request.isWeddingDateSet() && !Objects.equals(request.getWeddingDate(), event.getWeddingDate())) {
            event.setWeddingDate(request.getWeddingDate());
        }
        eventRepository.flush();
        return toResponse(event);
    }

    /**
     * Publica {@link EventDeletedEvent} antes do {@code DELETE}, na mesma
     * transação (§7); membros saem pela cascata do banco.
     */
    @Transactional
    public void delete(UUID eventId, UUID userId) {
        authorization.requireRole(eventId, userId, EventRole.OWNER);
        Event event = load(eventId);
        eventPublisher.publishEvent(new EventDeletedEvent(eventId));
        eventRepository.delete(event);
        eventRepository.flush();
    }

    private Event load(UUID eventId) {
        return eventRepository.findById(eventId).orElseThrow(EventNotFoundException::new);
    }

    EventResponse toResponse(Event event) {
        return new EventResponse(
                event.getId(),
                event.getTitle(),
                event.getDescription(),
                event.getWeddingDate(),
                daysUntil(event.getWeddingDate()),
                List.of(),
                event.getCreatedAt() == null ? null : event.getCreatedAt().toInstant());
    }

    /** Dias entre hoje, no fuso configurado, e a data; {@code null} sem data (regra 5). */
    Integer daysUntil(LocalDate weddingDate) {
        if (weddingDate == null) {
            return null;
        }
        return Math.toIntExact(ChronoUnit.DAYS.between(LocalDate.now(clock.withZone(zone)), weddingDate));
    }
}
