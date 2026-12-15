package com.auxiliocasamento.budget.infrastructure;

import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Consulta ao scaffold da tabela {@code vendors} criado pela migração do
 * {@code budget} (feature budget-core): até o módulo {@code vendors} existir, é
 * assim que {@code vendor_id} é validado (spec {@code budget.md} §5, regra 7).
 */
@Component
public class VendorScaffold {

    private final JdbcTemplate jdbc;

    public VendorScaffold(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public boolean existsInEvent(UUID eventId, UUID vendorId) {
        Integer found = jdbc.queryForObject(
                "SELECT count(*) FROM vendors WHERE id = ? AND event_id = ?", Integer.class, vendorId, eventId);
        return found != null && found > 0;
    }

    public String nameOf(UUID vendorId) {
        return jdbc.queryForObject("SELECT name FROM vendors WHERE id = ?", String.class, vendorId);
    }
}
