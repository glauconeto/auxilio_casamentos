package com.auxiliocasamento.budget.dto;

import com.auxiliocasamento.budget.domain.ExpenseStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** Corpo de `POST /events/{eventId}/expenses` (spec {@code budget.md} §3). */
@Schema(description = "Dados para registrar uma despesa")
public record CreateExpenseRequest(
        @Schema(description = "Categoria da despesa") @NotNull
        UUID categoryId,

        @Schema(description = "Fornecedor, quando houver") UUID vendorId,

        @Schema(description = "Descrição", example = "Degustação do buffet") @NotBlank @Size(max = 500)
        String description,

        @Schema(description = "Valor", example = "1500.00")
        @NotNull
        @DecimalMin("0.01")
        @Digits(integer = 10, fraction = 2)
        BigDecimal amount,

        @Schema(description = "Data da despesa") @NotNull LocalDate expenseDate,
        @Schema(description = "Prazo de pagamento") LocalDate dueDate,

        @Schema(description = "Status: PENDING ou PAID", example = "PENDING") @NotNull
        ExpenseStatus status,

        @Schema(description = "URL do comprovante no storage") @Size(max = 500)
        String receiptUrl,

        @Schema(description = "Observações") @Size(max = 2000)
        String notes) {}
