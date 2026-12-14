package com.auxiliocasamento.guests.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Resposta de RSVP de um convidado (spec {@code guests.md} §2, §5). */
@Entity
@Table(name = "guest_rsvps")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class GuestRsvp {

    @Id
    @GeneratedValue
    @Column(columnDefinition = "uuid", updatable = false, nullable = false)
    private UUID id;

    @Column(name = "guest_id", nullable = false, columnDefinition = "uuid")
    private UUID guestId;

    @Column(nullable = false)
    private boolean attending;

    @Column(name = "companions_count", nullable = false)
    private int companionsCount;

    @Column(columnDefinition = "text")
    private String notes;

    @Column(name = "responded_at", nullable = false)
    private OffsetDateTime respondedAt;

    public GuestRsvp(UUID guestId, boolean attending, int companionsCount, String notes) {
        this.guestId = guestId;
        this.attending = attending;
        this.companionsCount = companionsCount;
        this.notes = notes;
    }

    @PrePersist
    void onCreate() {
        this.respondedAt = OffsetDateTime.now().truncatedTo(ChronoUnit.MICROS);
    }
}
