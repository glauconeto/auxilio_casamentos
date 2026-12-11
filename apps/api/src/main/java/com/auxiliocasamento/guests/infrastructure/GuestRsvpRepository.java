package com.auxiliocasamento.guests.infrastructure;

import com.auxiliocasamento.guests.domain.GuestRsvp;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Repositório de respostas de RSVP (spec {@code guests.md} §2). */
public interface GuestRsvpRepository extends JpaRepository<GuestRsvp, UUID> {

    Optional<GuestRsvp> findByGuestId(UUID guestId);

    void deleteByGuestId(UUID guestId);
}
