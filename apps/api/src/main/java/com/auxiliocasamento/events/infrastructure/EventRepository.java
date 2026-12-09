package com.auxiliocasamento.events.infrastructure;

import com.auxiliocasamento.events.domain.Event;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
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

    /**
     * Carrega o evento com bloqueio de escrita: aceite de convite e saída
     * serializam por evento, para o limite de dois membros e a passagem da
     * titularidade não sofrerem corrida.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from Event e where e.id = :id")
    Optional<Event> findByIdForUpdate(@Param("id") UUID id);
}
