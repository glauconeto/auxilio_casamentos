package com.auxiliocasamento.guests.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Convidado de um evento (spec {@code guests.md} §2). */
@Entity
@Table(name = "guests")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Guest {

    @Id
    @GeneratedValue
    @Column(columnDefinition = "uuid", updatable = false, nullable = false)
    private UUID id;

    @Column(name = "event_id", nullable = false, columnDefinition = "uuid")
    private UUID eventId;

    @Column(name = "group_id", columnDefinition = "uuid")
    private UUID groupId;

    @Column(nullable = false, length = 255)
    private String name;

    @Column(length = 255)
    private String email;

    @Column(length = 30)
    private String phone;

    @Column(name = "companions_allowed", nullable = false)
    private int companionsAllowed;

    @Column(name = "dietary_restrictions", columnDefinition = "text")
    private String dietaryRestrictions;

    @Column(columnDefinition = "text")
    private String notes;

    @Enumerated(EnumType.STRING)
    @Column(name = "invite_status", nullable = false, length = 30)
    private InviteStatus inviteStatus;

    @Column(name = "rsvp_token", length = 64)
    private String rsvpToken;

    @Column(name = "rsvp_token_expires_at")
    private OffsetDateTime rsvpTokenExpiresAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    public Guest(
            UUID eventId,
            UUID groupId,
            String name,
            String email,
            String phone,
            int companionsAllowed,
            String dietaryRestrictions,
            String notes) {
        this.eventId = eventId;
        this.groupId = groupId;
        this.name = name;
        this.email = email;
        this.phone = phone;
        this.companionsAllowed = companionsAllowed;
        this.dietaryRestrictions = dietaryRestrictions;
        this.notes = notes;
        this.inviteStatus = InviteStatus.PENDING;
    }

    @PrePersist
    void onCreate() {
        OffsetDateTime now = OffsetDateTime.now().truncatedTo(ChronoUnit.MICROS);
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = OffsetDateTime.now().truncatedTo(ChronoUnit.MICROS);
    }
}
