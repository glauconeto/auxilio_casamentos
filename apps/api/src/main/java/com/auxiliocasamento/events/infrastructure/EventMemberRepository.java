package com.auxiliocasamento.events.infrastructure;

import com.auxiliocasamento.events.domain.EventMember;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface EventMemberRepository extends JpaRepository<EventMember, UUID> {

    Optional<EventMember> findByEventIdAndUserId(UUID eventId, UUID userId);
}
