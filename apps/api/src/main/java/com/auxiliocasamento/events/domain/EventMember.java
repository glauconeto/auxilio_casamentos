package com.auxiliocasamento.events.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.UUID;

/** Participação de uma pessoa em um evento, com papel (spec {@code events.md} §2). */
@Entity
@Table(name = "event_members")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class EventMember {

    @Id
    @GeneratedValue
    @Column(columnDefinition = "uuid", updatable = false, nullable = false)
    private UUID id;

    @Column(name = "event_id", nullable = false, columnDefinition = "uuid")
    private UUID eventId;

    @Column(name = "user_id", nullable = false, columnDefinition = "uuid")
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 50)
    private EventRole role;

    @Column(name = "invited_at", nullable = false)
    private OffsetDateTime invitedAt;

    public EventMember(UUID eventId, UUID userId, EventRole role) {
        this.eventId = eventId;
        this.userId = userId;
        this.role = role;
    }

    @PrePersist
    void onCreate() {
        this.invitedAt = OffsetDateTime.now();
    }
}
