package com.auxiliocasamento.budget.infrastructure;

import com.auxiliocasamento.budget.domain.Expense;
import com.auxiliocasamento.budget.domain.ExpenseStatus;
import jakarta.persistence.criteria.Predicate;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.domain.Specification;

/**
 * Filtros da listagem de despesas (spec {@code budget.md} §4).
 *
 * <p>O {@code Specification} é usado em vez de {@code @Query} porque o status
 * observado ({@code OVERDUE}) combina duas condições sobre a mesma coluna e a
 * comparação de parâmetro anulável com enum confunde a inferência de tipo do
 * PostgreSQL.
 */
public final class ExpenseSpecifications {

    private ExpenseSpecifications() {}

    public static Specification<Expense> matching(
            UUID eventId, UUID categoryId, ExpenseStatus status, LocalDate from, LocalDate to, LocalDate today) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("eventId"), eventId));
            if (categoryId != null) {
                predicates.add(cb.equal(root.get("categoryId"), categoryId));
            }
            jakarta.persistence.criteria.Path<LocalDate> dueDate = root.get("dueDate");
            jakarta.persistence.criteria.Path<LocalDate> expenseDate = root.get("expenseDate");
            if (status == ExpenseStatus.OVERDUE) {
                predicates.add(cb.equal(root.get("status"), ExpenseStatus.PENDING));
                predicates.add(cb.lessThan(dueDate, today));
            } else if (status == ExpenseStatus.PENDING) {
                predicates.add(cb.equal(root.get("status"), ExpenseStatus.PENDING));
                predicates.add(cb.or(cb.isNull(dueDate), cb.greaterThanOrEqualTo(dueDate, today)));
            } else if (status == ExpenseStatus.PAID) {
                predicates.add(cb.equal(root.get("status"), ExpenseStatus.PAID));
            }
            if (from != null) {
                predicates.add(cb.greaterThanOrEqualTo(expenseDate, from));
            }
            if (to != null) {
                predicates.add(cb.lessThanOrEqualTo(expenseDate, to));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }
}
