package com.auxiliocasamento.budget.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Despesa devolvida pela API (spec {@code budget.md} §3). */
@Schema(description = "Despesa do evento com categoria, fornecedor e status calculado")
public record ExpenseResponse(
        UUID id,
        UUID categoryId,
        String categoryName,
        UUID vendorId,
        String vendorName,
        String description,
        BigDecimal amount,
        LocalDate expenseDate,
        LocalDate dueDate,
        String status,
        String receiptUrl,
        String notes,
        Instant createdAt) {}
