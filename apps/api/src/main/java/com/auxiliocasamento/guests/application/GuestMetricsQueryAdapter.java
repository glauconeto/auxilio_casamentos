package com.auxiliocasamento.guests.application;

import com.auxiliocasamento.events.api.GuestMetricsData;
import com.auxiliocasamento.events.api.GuestMetricsQuery;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Implementa a porta de métricas declarada pelo {@code events} (feature
 * {@code events-dashboard}), mantendo o {@code guests} como único dono do cálculo.
 */
@Component
public class GuestMetricsQueryAdapter implements GuestMetricsQuery {

    private final GuestMetricsService metricsService;

    public GuestMetricsQueryAdapter(GuestMetricsService metricsService) {
        this.metricsService = metricsService;
    }

    @Override
    public GuestMetricsData getMetrics(UUID eventId) {
        var data = metricsService.calculate(eventId);
        return new GuestMetricsData(data.total(), data.confirmed(), data.declined(), data.pending());
    }
}
