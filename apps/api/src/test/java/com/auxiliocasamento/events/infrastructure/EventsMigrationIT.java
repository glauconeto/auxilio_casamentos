package com.auxiliocasamento.events.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/**
 * Esquema do {@code events} após as migrações (spec {@code events.md} §2;
 * feature events-core, V6). Roda contra o Postgres do Docker Compose.
 */
@SpringBootTest
class EventsMigrationIT {

    @Autowired
    private JdbcTemplate jdbc;

    @Value("${spring.datasource.url}")
    private String url;

    @Value("${spring.datasource.username}")
    private String username;

    @Value("${spring.datasource.password}")
    private String password;

    @Test
    @Tag("events-core.AC-18")
    @Tag("events-core.AV-27")
    @DisplayName("events.description é text anulável; event_members com FKs em cascata, unicidade e dois índices")
    void schemaAfterMigrations() {
        Map<String, Object> description = jdbc.queryForMap("""
                SELECT data_type, is_nullable FROM information_schema.columns
                WHERE table_schema = 'public' AND table_name = 'events' AND column_name = 'description'""");
        assertThat(description).containsEntry("data_type", "text").containsEntry("is_nullable", "YES");

        List<Map<String, Object>> foreignKeys = jdbc.queryForList("""
                SELECT confrelid::regclass::text AS target, confdeltype::text AS on_delete
                FROM pg_constraint
                WHERE conrelid = 'public.event_members'::regclass AND contype = 'f'
                ORDER BY 1""");
        assertThat(foreignKeys)
                .containsExactly(
                        Map.of("target", "events", "on_delete", "c"), Map.of("target", "users", "on_delete", "c"));

        String unique = jdbc.queryForObject("""
                SELECT pg_get_constraintdef(oid) FROM pg_constraint
                WHERE conrelid = 'public.event_members'::regclass AND contype = 'u'""", String.class);
        assertThat(unique).isEqualTo("UNIQUE (event_id, user_id)");

        List<String> indexes = jdbc.queryForList(
                "SELECT indexname FROM pg_indexes WHERE schemaname = 'public' AND tablename = 'event_members'",
                String.class);
        assertThat(indexes).contains("idx_event_members_event", "idx_event_members_user");
    }

    @Test
    @Tag("events-core.AC-18")
    @Tag("events-core.AV-27")
    @DisplayName("V6 sobre banco em V5 com evento existente: o titular vira membro OWNER")
    void existingEventsGetOwnerMember() {
        String database = "events_v6_" + UUID.randomUUID().toString().replace("-", "");
        String scratchUrl = url.substring(0, url.lastIndexOf('/') + 1) + database;
        jdbc.execute("CREATE DATABASE " + database);
        try {
            Flyway.configure()
                    .dataSource(scratchUrl, username, password)
                    .locations("classpath:db/migration")
                    .target("5")
                    .load()
                    .migrate();
            JdbcTemplate scratch = new JdbcTemplate(new DriverManagerDataSource(scratchUrl, username, password));
            UUID userId = scratch.queryForObject("""
                    INSERT INTO users (email, name, password_hash) VALUES ('v6@example.com', 'Ana', 'x')
                    RETURNING id""", UUID.class);
            UUID eventId = scratch.queryForObject(
                    "INSERT INTO events (owner_id, title) VALUES (?, 'Casamento') RETURNING id", UUID.class, userId);

            Flyway.configure()
                    .dataSource(scratchUrl, username, password)
                    .locations("classpath:db/migration")
                    .load()
                    .migrate();

            assertThat(scratch.queryForObject(
                            "SELECT role FROM event_members WHERE event_id = ? AND user_id = ?",
                            String.class,
                            eventId,
                            userId))
                    .isEqualTo("OWNER");
        } finally {
            jdbc.execute("DROP DATABASE IF EXISTS " + database + " WITH (FORCE)");
        }
    }

    @Test
    @Tag("events-members.AC-01")
    @Tag("events-members.AV-01")
    @DisplayName("event_members só aceita OWNER e tem joined_at no lugar de invited_at")
    void memberRoleCheckAndJoinedAt() {
        UUID userId = jdbc.queryForObject(
                "INSERT INTO users (email, name, password_hash) VALUES (?, 'Ana', 'x') RETURNING id",
                UUID.class,
                "v7-" + UUID.randomUUID() + "@example.com");
        UUID eventId = jdbc.queryForObject(
                "INSERT INTO events (owner_id, title) VALUES (?, 'Casamento') RETURNING id", UUID.class, userId);
        try {
            assertThatThrownBy(() -> jdbc.update(
                            "INSERT INTO event_members (event_id, user_id, role) VALUES (?, ?, 'VENDOR')",
                            eventId,
                            userId))
                    .isInstanceOf(DataAccessException.class);

            List<String> columns = jdbc.queryForList("""
                    SELECT column_name FROM information_schema.columns
                    WHERE table_schema = 'public' AND table_name = 'event_members'""", String.class);
            assertThat(columns).contains("joined_at").doesNotContain("invited_at");
        } finally {
            jdbc.update("DELETE FROM events WHERE id = ?", eventId);
            jdbc.update("DELETE FROM users WHERE id = ?", userId);
        }
    }
}
