package com.auxiliocasamento.events.domain;

/**
 * Papel de uma pessoa em um evento (spec {@code events.md} §5, regra 8): no MVP
 * só existe {@code OWNER}, o casal (ADR-010). O enum e a coluna ficam para que
 * papéis possam voltar sem refazer o modelo.
 */
public enum EventRole {
    OWNER
}
