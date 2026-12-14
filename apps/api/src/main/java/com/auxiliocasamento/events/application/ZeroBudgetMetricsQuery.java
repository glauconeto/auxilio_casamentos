package com.auxiliocasamento.events.application;

import com.auxiliocasamento.events.api.BudgetMetricsData;
import com.auxiliocasamento.events.api.BudgetMetricsQuery;
import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Implementação temporária da porta de orçamento enquanto o módulo {@code budget}
 * não existe (feature {@code events-dashboard}). A implementação real a substitui
 * quando o módulo for entregue.
 */
@Component
public class ZeroBudgetMetricsQuery implements BudgetMetricsQuery {

    @Override
    public BudgetMetricsData getMetrics(UUID eventId) {
        return new BudgetMetricsData(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, 0);
    }
}
