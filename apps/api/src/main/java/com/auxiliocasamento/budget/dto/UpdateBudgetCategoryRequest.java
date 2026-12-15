package com.auxiliocasamento.budget.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/**
 * Corpo de `PATCH /events/{eventId}/budget/categories/{categoryId}` (spec budget.md §3).
 *
 * <p>Campo ausente ou {@code null} preserva o valor atual.
 */
@Schema(description = "Atualização parcial de categoria de gasto")
public record UpdateBudgetCategoryRequest(
        @Schema(description = "Nome da categoria") @Size(max = 100)
        String name,

        @Schema(description = "Valor planejado") @DecimalMin("0") @Digits(integer = 10, fraction = 2)
        BigDecimal plannedAmount,

        @Schema(description = "Cor em hexadecimal") @Pattern(regexp = "^#[0-9A-Fa-f]{6}$")
        String color,

        @Schema(description = "Ordem de exibição") Integer sortOrder) {}
