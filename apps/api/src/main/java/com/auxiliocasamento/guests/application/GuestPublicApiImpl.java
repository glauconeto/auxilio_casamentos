package com.auxiliocasamento.guests.application;

import com.auxiliocasamento.guests.GuestMetricsData;
import com.auxiliocasamento.guests.GuestPublicApi;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Implementação da API pública do {@code guests} (spec {@code guests.md} §6). */
@Component
public class GuestPublicApiImpl implements GuestPublicApi {

    private final GuestMetricsService metricsService;

    public GuestPublicApiImpl(GuestMetricsService metricsService) {
        this.metricsService = metricsService;
    }

    @Override
    public GuestMetricsData getMetrics(UUID eventId) {
        return metricsService.calculate(eventId);
    }
}
