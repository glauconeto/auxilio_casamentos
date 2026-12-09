package com.auxiliocasamento.events.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

/**
 * Convite pendente de um evento (spec {@code events.md} §2 e §5, regra 6): no
 * máximo um por evento; o token só existe como hash SHA-256.
 */
@Entity
@Table(name = "event_invites")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class EventInvite {

    @Id
    @GeneratedValue
    @Column(columnDefinition = "uuid", updatable = false, nullable = false)
    private UUID id;

    @Column(name = "event_id", nullable = false, columnDefinition = "uuid")
    private UUID eventId;

    @Column(name = "token_hash", nullable = false, length = 64)
    private String tokenHash;

    @Column(name = "created_by", nullable = false, columnDefinition = "uuid")
    private UUID createdBy;

    @Column(name = "expires_at", nullable = false)
    private OffsetDateTime expiresAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    public EventInvite(UUID eventId, String tokenHash, UUID createdBy, OffsetDateTime expiresAt) {
        this.eventId = eventId;
        this.tokenHash = tokenHash;
        this.createdBy = createdBy;
        this.expiresAt = expiresAt.truncatedTo(ChronoUnit.MICROS);
    }

    @PrePersist
    void onCreate() {
        this.createdAt = OffsetDateTime.now().truncatedTo(ChronoUnit.MICROS);
    }
}
