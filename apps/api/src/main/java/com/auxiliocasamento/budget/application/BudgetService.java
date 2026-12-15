package com.auxiliocasamento.budget.application;

import com.auxiliocasamento.budget.domain.BudgetCategory;
import com.auxiliocasamento.budget.domain.Expense;
import com.auxiliocasamento.budget.domain.ExpenseStatus;
import com.auxiliocasamento.budget.dto.BudgetCategoryResponse;
import com.auxiliocasamento.budget.dto.BudgetSummaryResponse;
import com.auxiliocasamento.budget.dto.CreateBudgetCategoryRequest;
import com.auxiliocasamento.budget.dto.ExpenseSummary;
import com.auxiliocasamento.budget.dto.UpdateBudgetCategoryRequest;
import com.auxiliocasamento.budget.infrastructure.BudgetCategoryRepository;
import com.auxiliocasamento.budget.infrastructure.ExpenseRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Categorias e resumo do orçamento (spec {@code budget.md} §4 e §5). */
@Service
public class BudgetService {

    private final BudgetCategoryRepository categoryRepository;
    private final ExpenseRepository expenseRepository;
    private final BudgetEventAccess access;
    private final Clock clock;
    private final ZoneId zone;

    public BudgetService(
            BudgetCategoryRepository categoryRepository,
            ExpenseRepository expenseRepository,
            BudgetEventAccess access,
            Clock clock,
            @Value("${app.events.time-zone:America/Sao_Paulo}") String timeZone) {
        this.categoryRepository = categoryRepository;
        this.expenseRepository = expenseRepository;
        this.access = access;
        this.clock = clock;
        this.zone = ZoneId.of(timeZone);
    }

    @Transactional(readOnly = true)
    public BudgetSummaryResponse summary(UUID eventId, UUID userId) {
        access.requireMember(eventId, userId);
        List<BudgetCategory> categories = categoryRepository.findAllByEventId(eventId, sortByOrder());
        List<Expense> expenses = expenseRepository.findAllByEventId(eventId);
        Map<UUID, BigDecimal> spentByCategory = spentByCategory(expenses);

        List<BudgetCategoryResponse> responses = categories.stream()
                .map(category -> toResponse(category, spentByCategory.getOrDefault(category.getId(), BigDecimal.ZERO)))
                .toList();
        BigDecimal planned =
                categories.stream().map(BudgetCategory::getPlannedAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal spent = spentByCategory.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);

        LocalDate today = today();
        List<ExpenseSummary> upcomingDue = expenseRepository
                .findByEventIdAndStatusAndDueDateBetween(eventId, ExpenseStatus.PENDING, today, today.plusDays(7))
                .stream()
                .map(expense -> new ExpenseSummary(
                        expense.getId(),
                        expense.getDescription(),
                        expense.getAmount(),
                        expense.getExpenseDate(),
                        expense.getDueDate(),
                        ExpenseStatus.PENDING.name()))
                .toList();

        return new BudgetSummaryResponse(
                planned, spent, planned.subtract(spent), percentUsed(planned, spent), responses, upcomingDue);
    }

    @Transactional
    public BudgetCategoryResponse create(UUID eventId, UUID userId, CreateBudgetCategoryRequest request) {
        access.requireMember(eventId, userId);
        BudgetCategory category = categoryRepository.save(new BudgetCategory(
                eventId, request.name().strip(), request.plannedAmount(), request.color(), request.sortOrder()));
        return toResponse(
                category,
                spentByCategory(expenseRepository.findAllByEventId(eventId))
                        .getOrDefault(category.getId(), BigDecimal.ZERO));
    }

    @Transactional
    public BudgetCategoryResponse update(
            UUID eventId, UUID categoryId, UUID userId, UpdateBudgetCategoryRequest request) {
        access.requireMember(eventId, userId);
        BudgetCategory category = requireCategory(eventId, categoryId);
        if (request.name() != null) {
            category.setName(request.name().strip());
        }
        if (request.plannedAmount() != null) {
            category.setPlannedAmount(request.plannedAmount());
        }
        if (request.color() != null) {
            category.setColor(request.color());
        }
        if (request.sortOrder() != null) {
            category.setSortOrder(request.sortOrder());
        }
        return toResponse(
                category,
                spentByCategory(expenseRepository.findAllByEventId(eventId)).getOrDefault(categoryId, BigDecimal.ZERO));
    }

    @Transactional
    public void delete(UUID eventId, UUID categoryId, UUID userId) {
        access.requireMember(eventId, userId);
        BudgetCategory category = requireCategory(eventId, categoryId);
        List<Expense> linked = expenseRepository.findAllByCategoryId(category.getId());
        if (!linked.isEmpty()) {
            throw new CannotDeleteCategoryWithExpensesException(linked.stream()
                    .map(expense -> Map.<String, Object>of(
                            "id", expense.getId(),
                            "description", expense.getDescription(),
                            "amount", expense.getAmount()))
                    .toList());
        }
        categoryRepository.delete(category);
    }

    BudgetCategory requireCategory(UUID eventId, UUID categoryId) {
        return categoryRepository
                .findByEventIdAndId(eventId, categoryId)
                .orElseThrow(BudgetCategoryNotFoundException::new);
    }

    /** Somatório de {@code PAID} e {@code PENDING}, incluindo as vencidas calculadas (§5, regra 2). */
    static Map<UUID, BigDecimal> spentByCategory(List<Expense> expenses) {
        return expenses.stream()
                .filter(expense ->
                        expense.getStatus() == ExpenseStatus.PENDING || expense.getStatus() == ExpenseStatus.PAID)
                .collect(Collectors.groupingBy(
                        Expense::getCategoryId,
                        Collectors.reducing(BigDecimal.ZERO, Expense::getAmount, BigDecimal::add)));
    }

    private BudgetCategoryResponse toResponse(BudgetCategory category, BigDecimal spent) {
        BigDecimal planned = category.getPlannedAmount();
        return new BudgetCategoryResponse(
                category.getId(),
                category.getName(),
                planned,
                spent,
                planned.subtract(spent),
                spent.compareTo(planned) > 0,
                category.getColor(),
                category.getSortOrder());
    }

    static int percentUsed(BigDecimal planned, BigDecimal spent) {
        if (planned.compareTo(BigDecimal.ZERO) > 0) {
            return spent.multiply(BigDecimal.valueOf(100))
                    .divide(planned, 0, RoundingMode.HALF_UP)
                    .intValue();
        }
        return spent.compareTo(BigDecimal.ZERO) > 0 ? 100 : 0;
    }

    private Sort sortByOrder() {
        return Sort.by(Sort.Order.asc("sortOrder"), Sort.Order.asc("id"));
    }

    private LocalDate today() {
        return LocalDate.now(clock.withZone(zone));
    }
}
