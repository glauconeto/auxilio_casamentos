package com.auxiliocasamento.events.infrastructure;

import com.auxiliocasamento.events.domain.Event;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

public interface EventRepository extends JpaRepository<Event, UUID> {

    /** Eventos de que a pessoa é membro, em qualquer papel (spec {@code events.md} §4). */
    @Query(value = """
            select e from Event e
            where exists (select 1 from EventMember m where m.eventId = e.id and m.userId = :userId)
            """,
            countQuery = """
            select count(e) from Event e
            where exists (select 1 from EventMember m where m.eventId = e.id and m.userId = :userId)
            """)
    Page<Event> findAllByMember(@Param("userId") UUID userId, Pageable pageable);

    boolean existsByOwnerId(UUID ownerId);
}
