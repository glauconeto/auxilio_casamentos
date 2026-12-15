package com.auxiliocasamento.budget.application;

import com.auxiliocasamento.budget.domain.BudgetCategory;
import com.auxiliocasamento.budget.domain.Expense;
import com.auxiliocasamento.budget.domain.ExpenseStatus;
import com.auxiliocasamento.budget.dto.CreateExpenseRequest;
import com.auxiliocasamento.budget.dto.ExpenseResponse;
import com.auxiliocasamento.budget.dto.UpdateExpenseRequest;
import com.auxiliocasamento.budget.infrastructure.BudgetCategoryRepository;
import com.auxiliocasamento.budget.infrastructure.ExpenseRepository;
import com.auxiliocasamento.budget.infrastructure.ExpenseSpecifications;
import com.auxiliocasamento.budget.infrastructure.VendorScaffold;
import com.auxiliocasamento.shared.api.PageQuery;
import com.auxiliocasamento.shared.dto.PageResponse;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Registro e consulta de despesas (spec {@code budget.md} §4 e §5). */
@Service
public class ExpenseService {

    private final ExpenseRepository expenseRepository;
    private final BudgetCategoryRepository categoryRepository;
    private final BudgetService budgetService;
    private final VendorScaffold vendors;
    private final BudgetEventAccess access;
    private final Clock clock;
    private final ZoneId zone;

    public ExpenseService(
            ExpenseRepository expenseRepository,
            BudgetCategoryRepository categoryRepository,
            BudgetService budgetService,
            VendorScaffold vendors,
            BudgetEventAccess access,
            Clock clock,
            @Value("${app.events.time-zone:America/Sao_Paulo}") String timeZone) {
        this.expenseRepository = expenseRepository;
        this.categoryRepository = categoryRepository;
        this.budgetService = budgetService;
        this.vendors = vendors;
        this.access = access;
        this.clock = clock;
        this.zone = ZoneId.of(timeZone);
    }

    @Transactional
    public ExpenseResponse create(UUID eventId, UUID userId, CreateExpenseRequest request) {
        access.requireMember(eventId, userId);
        rejectDerivedStatus(request.status());
        BudgetCategory category = budgetService.requireCategory(eventId, request.categoryId());
        requireVendor(eventId, request.vendorId());
        Expense saved = expenseRepository.save(new Expense(
                eventId,
                category.getId(),
                request.vendorId(),
                request.description().strip(),
                request.amount(),
                request.expenseDate(),
                request.dueDate(),
                request.status(),
                request.receiptUrl(),
                request.notes()));
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public PageResponse<ExpenseResponse> list(
            UUID eventId,
            UUID userId,
            UUID categoryId,
            ExpenseStatus status,
            LocalDate from,
            LocalDate to,
            PageQuery page) {
        access.requireMember(eventId, userId);
        LocalDate today = today();
        return PageResponse.of(expenseRepository
                .findAll(
                        ExpenseSpecifications.matching(eventId, categoryId, status, from, to, today), page.toPageable())
                .map(this::toResponse));
    }

    @Transactional(readOnly = true)
    public ExpenseResponse get(UUID eventId, UUID expenseId, UUID userId) {
        access.requireMember(eventId, userId);
        return toResponse(requireExpense(eventId, expenseId));
    }

    @Transactional
    public ExpenseResponse update(UUID eventId, UUID expenseId, UUID userId, UpdateExpenseRequest request) {
        access.requireMember(eventId, userId);
        rejectDerivedStatus(request.status());
        Expense expense = requireExpense(eventId, expenseId);
        if (request.categoryId() != null) {
            expense.setCategoryId(
                    budgetService.requireCategory(eventId, request.categoryId()).getId());
        }
        if (request.vendorId() != null) {
            requireVendor(eventId, request.vendorId());
            expense.setVendorId(request.vendorId());
        }
        if (request.description() != null) {
            expense.setDescription(request.description().strip());
        }
        if (request.amount() != null) {
            expense.setAmount(request.amount());
        }
        if (request.expenseDate() != null) {
            expense.setExpenseDate(request.expenseDate());
        }
        if (request.dueDate() != null) {
            expense.setDueDate(request.dueDate());
        }
        if (request.status() != null) {
            expense.setStatus(request.status());
        }
        if (request.receiptUrl() != null) {
            expense.setReceiptUrl(request.receiptUrl());
        }
        if (request.notes() != null) {
            expense.setNotes(request.notes());
        }
        return toResponse(expense);
    }

    @Transactional
    public void delete(UUID eventId, UUID expenseId, UUID userId) {
        access.requireMember(eventId, userId);
        expenseRepository.delete(requireExpense(eventId, expenseId));
    }

    private Expense requireExpense(UUID eventId, UUID expenseId) {
        return expenseRepository.findByEventIdAndId(eventId, expenseId).orElseThrow(ExpenseNotFoundException::new);
    }

    /** {@code OVERDUE} é calculado pela regra 4; só {@code PENDING} e {@code PAID} são graváveis. */
    private void rejectDerivedStatus(ExpenseStatus status) {
        if (status == ExpenseStatus.OVERDUE) {
            throw new DerivedStatusException();
        }
    }

    private void requireVendor(UUID eventId, UUID vendorId) {
        if (vendorId != null && !vendors.existsInEvent(eventId, vendorId)) {
            throw new InvalidVendorException();
        }
    }

    private ExpenseResponse toResponse(Expense expense) {
        String categoryName = categoryRepository
                .findById(expense.getCategoryId())
                .map(BudgetCategory::getName)
                .orElse(null);
        String vendorName = expense.getVendorId() == null ? null : vendorName(expense.getVendorId());
        return new ExpenseResponse(
                expense.getId(),
                expense.getCategoryId(),
                categoryName,
                expense.getVendorId(),
                vendorName,
                expense.getDescription(),
                expense.getAmount(),
                expense.getExpenseDate(),
                expense.getDueDate(),
                effectiveStatus(expense),
                expense.getReceiptUrl(),
                expense.getNotes(),
                expense.getCreatedAt() == null ? null : expense.getCreatedAt().toInstant());
    }

    private String vendorName(UUID vendorId) {
        try {
            return vendors.nameOf(vendorId);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Status observado: {@code PENDING} com prazo anterior a hoje é devolvido como {@code OVERDUE}. */
    private String effectiveStatus(Expense expense) {
        boolean overdue = expense.getStatus() == ExpenseStatus.PENDING
                && expense.getDueDate() != null
                && expense.getDueDate().isBefore(today());
        return overdue ? ExpenseStatus.OVERDUE.name() : expense.getStatus().name();
    }

    private LocalDate today() {
        return LocalDate.now(clock.withZone(zone));
    }
}
