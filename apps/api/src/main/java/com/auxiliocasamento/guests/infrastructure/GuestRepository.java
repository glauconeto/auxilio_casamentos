package com.auxiliocasamento.guests.infrastructure;

import com.auxiliocasamento.guests.domain.Guest;
import com.auxiliocasamento.guests.domain.InviteStatus;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Consultas da lista de convidados (spec {@code guests.md} §4). */
public interface GuestRepository extends JpaRepository<Guest, UUID> {

    Optional<Guest> findByEventIdAndId(UUID eventId, UUID id);

    Optional<Guest> findByRsvpToken(String rsvpToken);

    /**
     * Carrega o convidado do token com bloqueio de escrita: as submissões de RSVP do mesmo
     * convidado passam uma por vez, e a segunda já encontra a resposta gravada pela primeira.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select g from Guest g where g.rsvpToken = :rsvpToken")
    Optional<Guest> findByRsvpTokenForUpdate(@Param("rsvpToken") String rsvpToken);

    List<Guest> findAllByEventId(UUID eventId);

    /** Explicita o desvinculamento em memória; o banco também usa ON DELETE SET NULL. */
    @Modifying
    @Query("update Guest g set g.groupId = null where g.groupId = :groupId")
    void clearGroup(@Param("groupId") UUID groupId);

    @Query(value = """
            select g from Guest g
            where g.eventId = :eventId
              and (:groupId is null or g.groupId = :groupId)
              and (:inviteStatus is null or g.inviteStatus = :inviteStatus)
              and (:attending is null or exists (
                    select 1 from GuestRsvp r where r.guestId = g.id and r.attending = :attending))
              and (:search is null or lower(g.name) like lower(concat('%', cast(:search as string), '%'))
                    or lower(g.email) like lower(concat('%', cast(:search as string), '%')))
            """, countQuery = """
            select count(g) from Guest g
            where g.eventId = :eventId
              and (:groupId is null or g.groupId = :groupId)
              and (:inviteStatus is null or g.inviteStatus = :inviteStatus)
              and (:attending is null or exists (
                    select 1 from GuestRsvp r where r.guestId = g.id and r.attending = :attending))
              and (:search is null or lower(g.name) like lower(concat('%', cast(:search as string), '%'))
                    or lower(g.email) like lower(concat('%', cast(:search as string), '%')))
            """)
    Page<Guest> search(
            @Param("eventId") UUID eventId,
            @Param("groupId") UUID groupId,
            @Param("inviteStatus") InviteStatus inviteStatus,
            @Param("attending") Boolean attending,
            @Param("search") String search,
            Pageable pageable);
}
