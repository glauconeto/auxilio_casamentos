package com.auxiliocasamento.guests;

import java.util.UUID;

/** API pública do {@code guests} para o dashboard do {@code events} (spec {@code guests.md} §6). */
public interface GuestPublicApi {

    GuestMetricsData getMetrics(UUID eventId);
}
