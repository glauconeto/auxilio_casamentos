package com.auxiliocasamento.budget.infrastructure;

import com.auxiliocasamento.budget.domain.BudgetCategory;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BudgetCategoryRepository extends JpaRepository<BudgetCategory, UUID> {

    List<BudgetCategory> findAllByEventId(UUID eventId, Sort sort);

    Optional<BudgetCategory> findByEventIdAndId(UUID eventId, UUID id);
}
