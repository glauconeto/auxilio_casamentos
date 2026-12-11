package com.auxiliocasamento.events.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

/** Resumo orçamentário no dashboard (spec {@code events.md} §3). */
@Schema(description = "Planejado, gasto, restante e percentual usado")
public record BudgetMetrics(BigDecimal planned, BigDecimal spent, BigDecimal remaining, int percentUsed) {}
