package com.auxiliocasamento.events.api;

import java.util.UUID;

/**
 * Porta de métricas de convidados para o dashboard: o {@code events} declara,
 * o {@code guests} implementa (feature {@code events-dashboard}).
 *
 * <p>Inverte a dependência — o {@code events} não chama o {@code guests}
 * diretamente, evitando ciclo com o {@code EventPublicApi} que o guests consome.
 */
public interface GuestMetricsQuery {

    GuestMetricsData getMetrics(UUID eventId);
}
