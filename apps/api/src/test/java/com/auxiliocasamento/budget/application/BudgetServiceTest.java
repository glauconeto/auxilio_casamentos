package com.auxiliocasamento.budget.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.auxiliocasamento.budget.domain.Expense;
import com.auxiliocasamento.budget.domain.ExpenseStatus;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Regras de cálculo do orçamento isoladas (spec {@code budget.md} §5, regras 2 e 3). */
class BudgetServiceTest {

    private static final UUID EVENT = UUID.randomUUID();
    private static final UUID FIRST = UUID.randomUUID();
    private static final UUID SECOND = UUID.randomUUID();

    private Expense expense(UUID categoryId, String amount, ExpenseStatus status) {
        return new Expense(
                EVENT,
                categoryId,
                null,
                "despesa",
                new BigDecimal(amount),
                LocalDate.of(2026, 11, 1),
                null,
                status,
                null,
                null);
    }

    @Test
    @Tag("budget-core.AC-03")
    @Tag("budget-core.AV-03")
    @DisplayName("realizado soma PAID e PENDING por categoria")
    void spentSumsPendingAndPaid() {
        Map<UUID, BigDecimal> spent = BudgetService.spentByCategory(List.of(
                expense(FIRST, "200.00", ExpenseStatus.PAID),
                expense(FIRST, "300.00", ExpenseStatus.PENDING),
                expense(SECOND, "50.00", ExpenseStatus.PENDING)));

        assertThat(spent.get(FIRST)).isEqualByComparingTo("500.00");
        assertThat(spent.get(SECOND)).isEqualByComparingTo("50.00");
    }

    @Test
    @Tag("budget-core.AC-03")
    @Tag("budget-core.AV-03")
    @DisplayName("percentual usado: planeado zero e arredondamento")
    void percentUsed() {
        assertThat(BudgetService.percentUsed(new BigDecimal("1000"), new BigDecimal("400")))
                .isEqualTo(40);
        assertThat(BudgetService.percentUsed(new BigDecimal("1000"), new BigDecimal("1000.50")))
                .isEqualTo(100);
        assertThat(BudgetService.percentUsed(BigDecimal.ZERO, BigDecimal.ZERO)).isZero();
        assertThat(BudgetService.percentUsed(BigDecimal.ZERO, new BigDecimal("10")))
                .isEqualTo(100);
    }
}
