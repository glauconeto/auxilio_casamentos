package com.auxiliocasamento.budget.dto;

import com.auxiliocasamento.budget.domain.ExpenseStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Corpo de `PATCH /events/{eventId}/expenses/{expenseId}` (spec {@code budget.md} §3).
 *
 * <p>Campo ausente ou {@code null} preserva o valor atual.
 */
@Schema(description = "Atualização parcial de despesa")
public record UpdateExpenseRequest(
        @Schema(description = "Categoria da despesa") UUID categoryId,
        @Schema(description = "Fornecedor, quando houver") UUID vendorId,
        @Schema(description = "Descrição") @Size(max = 500) String description,

        @Schema(description = "Valor") @DecimalMin("0.01") @Digits(integer = 10, fraction = 2)
        BigDecimal amount,

        @Schema(description = "Data da despesa") LocalDate expenseDate,
        @Schema(description = "Prazo de pagamento") LocalDate dueDate,
        @Schema(description = "Status: PENDING ou PAID") ExpenseStatus status,

        @Schema(description = "URL do comprovante no storage") @Size(max = 500)
        String receiptUrl,

        @Schema(description = "Observações") @Size(max = 2000)
        String notes) {}
