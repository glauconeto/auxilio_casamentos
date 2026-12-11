package com.auxiliocasamento.guests.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/** Schema do módulo {@code guests} após as migrações (spec guests.md §2). */
@SpringBootTest
class GuestsMigrationIT {

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @Tag("guests-core.AC-01")
    @Tag("guests-core.AV-01")
    @DisplayName("tabelas, FKs, índices e default de invite_status após V8")
    void schemaAfterMigrations() {
        List<String> tables = jdbc.queryForList("""
                SELECT table_name FROM information_schema.tables
                WHERE table_schema = 'public' AND table_name IN ('guest_groups', 'guests', 'guest_rsvps')
                ORDER BY table_name""", String.class);
        assertThat(tables).containsExactly("guest_groups", "guest_rsvps", "guests");

        String statusDefault = jdbc.queryForObject("""
                SELECT column_default FROM information_schema.columns
                WHERE table_schema = 'public' AND table_name = 'guests' AND column_name = 'invite_status'""", String.class);
        assertThat(statusDefault).contains("PENDING");

        List<Map<String, Object>> fks = jdbc.queryForList("""
                SELECT conrelid::regclass::text AS source, confrelid::regclass::text AS target,
                       confdeltype::text AS on_delete
                FROM pg_constraint
                WHERE contype = 'f' AND conrelid IN (
                    'public.guest_groups'::regclass, 'public.guests'::regclass, 'public.guest_rsvps'::regclass)
                ORDER BY 1, 2""");
        assertThat(fks)
                .contains(
                        Map.of("source", "guest_groups", "target", "events", "on_delete", "c"),
                        Map.of("source", "guests", "target", "events", "on_delete", "c"),
                        Map.of("source", "guests", "target", "guest_groups", "on_delete", "n"),
                        Map.of("source", "guest_rsvps", "target", "guests", "on_delete", "c"));

        for (String index :
                List.of("idx_guests_event", "idx_guests_group", "idx_guests_rsvp_token", "idx_guest_rsvps_guest")) {
            assertThat(jdbc.queryForObject(
                            "SELECT count(*) FROM pg_indexes WHERE schemaname = 'public' AND indexname = ?",
                            Integer.class,
                            index))
                    .isEqualTo(1);
        }
    }

    @Test
    @Tag("guests-core.AC-01")
    @Tag("guests-core.AV-08")
    @DisplayName("excluir grupo desvincula convidado; excluir convidado apaga o RSVP")
    void cascadeEffects() {
        String email = "migration-" + UUID.randomUUID() + "@example.com";
        UUID userId = jdbc.queryForObject(
                "INSERT INTO users (email, name, password_hash) VALUES (?, 'Ana', 'x') RETURNING id",
                UUID.class,
                email);
        UUID eventId = jdbc.queryForObject(
                "INSERT INTO events (owner_id, title) VALUES (?, 'Casamento') RETURNING id", UUID.class, userId);
        UUID groupId = jdbc.queryForObject(
                "INSERT INTO guest_groups (event_id, name) VALUES (?, 'Amigos') RETURNING id", UUID.class, eventId);
        UUID guestId = jdbc.queryForObject("""
                INSERT INTO guests (event_id, group_id, name) VALUES (?, ?, 'Ana') RETURNING id""", UUID.class, eventId, groupId);
        jdbc.update("INSERT INTO guest_rsvps (guest_id, attending) VALUES (?, true)", guestId);

        try {
            jdbc.update("DELETE FROM guest_groups WHERE id = ?", groupId);
            assertThat(jdbc.queryForObject("SELECT group_id FROM guests WHERE id = ?", UUID.class, guestId))
                    .isNull();

            jdbc.update("DELETE FROM guests WHERE id = ?", guestId);
            assertThat(jdbc.queryForObject(
                            "SELECT count(*) FROM guest_rsvps WHERE guest_id = ?", Integer.class, guestId))
                    .isZero();
        } finally {
            jdbc.update("DELETE FROM events WHERE id = ?", eventId);
            jdbc.update("DELETE FROM users WHERE id = ?", userId);
        }
    }
}
