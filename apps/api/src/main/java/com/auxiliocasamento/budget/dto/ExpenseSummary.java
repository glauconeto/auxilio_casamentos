package com.auxiliocasamento.budget.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** Despesa resumida no relatório do orçamento (spec {@code budget.md} §3). */
@Schema(description = "Resumo de despesa que vence em breve")
public record ExpenseSummary(
        UUID id, String description, BigDecimal amount, LocalDate expenseDate, LocalDate dueDate, String status) {}
