package com.auxiliocasamento.events.domain;

/**
 * Papel de uma pessoa em um evento (spec {@code events.md} §6):
 * {@code OWNER > ASSESSOR > COLLABORATOR}; {@code VENDOR} fica fora da
 * hierarquia e não satisfaz nenhum papel mínimo.
 */
public enum EventRole {
    OWNER(3),
    ASSESSOR(2),
    COLLABORATOR(1),
    VENDOR(0);

    private final int rank;

    EventRole(int rank) {
        this.rank = rank;
    }

    /** true se este papel alcança o papel mínimo exigido. */
    public boolean satisfies(EventRole minimum) {
        return rank > 0 && rank >= minimum.rank;
    }
}
