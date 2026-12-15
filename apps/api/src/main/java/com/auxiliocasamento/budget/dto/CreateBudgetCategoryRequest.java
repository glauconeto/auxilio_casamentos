package com.auxiliocasamento.budget.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/** Corpo de `POST /events/{eventId}/budget/categories` (spec budget.md §3). */
@Schema(description = "Dados para criar uma categoria de gasto")
public record CreateBudgetCategoryRequest(
        @Schema(description = "Nome da categoria", example = "Recepção") @NotBlank @Size(max = 100)
        String name,

        @Schema(description = "Valor planejado", example = "20000.00")
        @NotNull
        @DecimalMin("0")
        @Digits(integer = 10, fraction = 2)
        BigDecimal plannedAmount,

        @Schema(description = "Cor em hexadecimal", example = "#3B82F6") @Pattern(regexp = "^#[0-9A-Fa-f]{6}$")
        String color,

        @Schema(description = "Ordem de exibição", example = "0")
        int sortOrder) {}
