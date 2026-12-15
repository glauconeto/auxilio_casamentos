package com.auxiliocasamento.guests.infrastructure;

import com.auxiliocasamento.guests.domain.GuestGroup;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;

/** Repositório de grupos de convidados (spec {@code guests.md} §4). */
public interface GuestGroupRepository extends JpaRepository<GuestGroup, UUID> {

    List<GuestGroup> findAllByEventId(UUID eventId, Sort sort);

    Optional<GuestGroup> findByEventIdAndId(UUID eventId, UUID id);

    /** Grupos do evento com esse nome, sem diferenciar maiúsculas: o nome não é único no evento. */
    List<GuestGroup> findAllByEventIdAndNameIgnoreCase(UUID eventId, String name);
}
