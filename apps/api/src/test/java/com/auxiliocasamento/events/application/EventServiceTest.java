package com.auxiliocasamento.events.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.auxiliocasamento.events.api.EventCreatedEvent;
import com.auxiliocasamento.events.domain.Event;
import com.auxiliocasamento.events.dto.CreateEventRequest;
import com.auxiliocasamento.events.infrastructure.EventMemberRepository;
import com.auxiliocasamento.events.infrastructure.EventRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * Regras do {@link EventService} sem banco (spec {@code events.md} §5 e §7):
 * cálculo de {@code daysUntilWedding} com relógio fixo e publicação na criação.
 */
class EventServiceTest {

    private final EventRepository eventRepository = mock(EventRepository.class);
    private final EventMemberRepository memberRepository = mock(EventMemberRepository.class);
    private final ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);

    private EventService serviceAt(String instant) {
        Clock clock = Clock.fixed(Instant.parse(instant), ZoneOffset.UTC);
        return new EventService(
                eventRepository,
                memberRepository,
                new EventAuthorizationService(memberRepository, eventRepository),
                publisher,
                clock,
                "America/Sao_Paulo");
    }

    @Test
    @Tag("events-core.AC-03")
    @Tag("events-core.AV-04")
    @DisplayName("23h30 em São Paulo (02h30 UTC do dia seguinte) ainda conta o dia local: falta 1 dia")
    void daysUntilUsesConfiguredTimeZone() {
        // 2027-06-14T02:30Z = 2027-06-13T23:30-03:00
        EventService service = serviceAt("2027-06-14T02:30:00Z");

        assertThat(service.daysUntil(LocalDate.parse("2027-06-14"))).isEqualTo(1);
    }

    @Test
    @Tag("events-core.AC-03")
    @Tag("events-core.AV-05")
    @DisplayName("no próprio dia → 0; data passada → negativo; sem data → null")
    void daysUntilSameDayPastAndMissing() {
        EventService service = serviceAt("2027-06-14T15:00:00Z");

        assertThat(service.daysUntil(LocalDate.parse("2027-06-14"))).isZero();
        assertThat(service.daysUntil(LocalDate.parse("2027-06-04"))).isEqualTo(-10);
        assertThat(service.daysUntil(null)).isNull();
    }

    @Test
    @Tag("events-core.AC-05")
    @Tag("events-core.AV-06")
    @DisplayName("criar evento publica EventCreatedEvent com o eventId criado e o ownerId do token")
    void createPublishesEventCreatedEvent() {
        UUID ownerId = UUID.randomUUID();
        UUID eventId = UUID.randomUUID();
        when(eventRepository.saveAndFlush(any(Event.class))).thenAnswer(invocation -> {
            Event event = invocation.getArgument(0);
            ReflectionTestUtils.setField(event, "id", eventId);
            return event;
        });

        serviceAt("2027-01-01T12:00:00Z").create(ownerId, new CreateEventRequest("Casamento", null, null));

        verify(publisher).publishEvent(new EventCreatedEvent(eventId, ownerId));
    }
}
