package com.auxiliocasamento.events.infrastructure;

import com.auxiliocasamento.events.domain.EventInvite;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface EventInviteRepository extends JpaRepository<EventInvite, UUID> {

    Optional<EventInvite> findByTokenHash(String tokenHash);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from EventInvite i where i.eventId = :eventId")
    int deleteByEventId(@Param("eventId") UUID eventId);
}
