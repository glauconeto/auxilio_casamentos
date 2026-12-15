package com.auxiliocasamento.budget.domain;

/** Status da despesa (spec {@code budget.md} §2). {@code OVERDUE} é calculado, nunca persistido. */
public enum ExpenseStatus {
    PENDING,
    PAID,
    OVERDUE
}
