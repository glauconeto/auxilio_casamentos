package com.auxiliocasamento.guests.application;

import com.auxiliocasamento.guests.GuestMetricsData;
import com.auxiliocasamento.guests.domain.Guest;
import com.auxiliocasamento.guests.domain.GuestRsvp;
import com.auxiliocasamento.guests.infrastructure.GuestRepository;
import com.auxiliocasamento.guests.infrastructure.GuestRsvpRepository;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Métricas agregadas da lista de convidados (spec {@code guests.md} §1 e §6). */
@Service
public class GuestMetricsService {

    private final GuestRepository guestRepository;
    private final GuestRsvpRepository rsvpRepository;
    private final GuestEventAccess access;

    public GuestMetricsService(
            GuestRepository guestRepository, GuestRsvpRepository rsvpRepository, GuestEventAccess access) {
        this.guestRepository = guestRepository;
        this.rsvpRepository = rsvpRepository;
        this.access = access;
    }

    @Transactional(readOnly = true)
    public GuestMetricsData getMetrics(UUID eventId, UUID userId) {
        access.requireMember(eventId, userId);
        return calculate(eventId);
    }

    /** Chamado também pela API pública; não exige usuário autenticado (a autorização é de módulo). */
    @Transactional(readOnly = true)
    public GuestMetricsData calculate(UUID eventId) {
        List<Guest> guests = guestRepository.findAllByEventId(eventId);
        Map<UUID, GuestRsvp> answers =
                rsvpRepository
                        .findAllByGuestIdIn(guests.stream().map(Guest::getId).toList())
                        .stream()
                        .collect(Collectors.toMap(GuestRsvp::getGuestId, Function.identity()));

        int confirmed = 0;
        int declined = 0;
        int seats = 0;
        for (Guest guest : guests) {
            GuestRsvp answer = answers.get(guest.getId());
            if (answer == null) {
                continue;
            }
            if (answer.isAttending()) {
                confirmed++;
                seats += answer.getCompanionsCount();
            } else {
                declined++;
            }
        }
        return new GuestMetricsData(
                guests.size(), confirmed, declined, guests.size() - confirmed - declined, confirmed + seats);
    }
}
