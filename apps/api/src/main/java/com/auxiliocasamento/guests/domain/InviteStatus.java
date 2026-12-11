package com.auxiliocasamento.guests.domain;

/** Status do convite (spec {@code guests.md} §2). */
public enum InviteStatus {
    PENDING,
    SENT,
    VIEWED,
    RESPONDED
}
