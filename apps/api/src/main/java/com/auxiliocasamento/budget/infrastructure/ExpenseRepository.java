package com.auxiliocasamento.budget.infrastructure;

import com.auxiliocasamento.budget.domain.Expense;
import com.auxiliocasamento.budget.domain.ExpenseStatus;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/** Repositório de despesas; filtros dinâmicos por {@link ExpenseSpecifications}. */
public interface ExpenseRepository extends JpaRepository<Expense, UUID>, JpaSpecificationExecutor<Expense> {

    Optional<Expense> findByEventIdAndId(UUID eventId, UUID id);

    List<Expense> findAllByCategoryId(UUID categoryId);

    List<Expense> findAllByEventId(UUID eventId);

    /** Despesas a vencer entre as datas (spec {@code budget.md} §3 e §5, regra 4). */
    List<Expense> findByEventIdAndStatusAndDueDateBetween(
            UUID eventId, ExpenseStatus status, LocalDate from, LocalDate to);
}
