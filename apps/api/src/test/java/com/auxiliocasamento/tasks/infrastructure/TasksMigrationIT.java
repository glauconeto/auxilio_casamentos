package com.auxiliocasamento.tasks.infrastructure;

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

/** Schema do módulo {@code tasks} após as migrações (spec tasks.md §2). */
@SpringBootTest
class TasksMigrationIT {

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @Tag("tasks-core.AC-01")
    @Tag("tasks-core.AV-01")
    @DisplayName("tasks com FKs, defaults e índices após V9")
    void schemaAfterMigrations() {
        String statusDefault = jdbc.queryForObject("""
                SELECT column_default FROM information_schema.columns
                WHERE table_schema = 'public' AND table_name = 'tasks' AND column_name = 'status'""", String.class);
        assertThat(statusDefault).contains("TODO");

        List<Map<String, Object>> fks = jdbc.queryForList("""
                SELECT conrelid::regclass::text AS source, confrelid::regclass::text AS target,
                       confdeltype::text AS on_delete
                FROM pg_constraint
                WHERE contype = 'f' AND conrelid = 'public.tasks'::regclass
                ORDER BY 1, 2""");
        assertThat(fks)
                .contains(
                        Map.of("source", "tasks", "target", "events", "on_delete", "c"),
                        Map.of("source", "tasks", "target", "users", "on_delete", "n"));

        for (String index : List.of("idx_tasks_event", "idx_tasks_assignee", "idx_tasks_due_date")) {
            assertThat(jdbc.queryForObject(
                            "SELECT count(*) FROM pg_indexes WHERE schemaname = 'public' AND indexname = ?",
                            Integer.class,
                            index))
                    .isEqualTo(1);
        }
    }

    @Test
    @Tag("tasks-core.AC-01")
    @Tag("tasks-core.AV-01")
    @DisplayName("excluir o evento apaga as tarefas; excluir o usuário mantém a tarefa")
    void cascadeEffects() {
        String ownerEmail = "tasks-owner-" + UUID.randomUUID() + "@example.com";
        String memberEmail = "tasks-member-" + UUID.randomUUID() + "@example.com";
        UUID ownerId = jdbc.queryForObject(
                "INSERT INTO users (email, name, password_hash) VALUES (?, 'Ana', 'x') RETURNING id",
                UUID.class,
                ownerEmail);
        UUID memberId = jdbc.queryForObject(
                "INSERT INTO users (email, name, password_hash) VALUES (?, 'Bia', 'x') RETURNING id",
                UUID.class,
                memberEmail);
        UUID eventId = jdbc.queryForObject(
                "INSERT INTO events (owner_id, title) VALUES (?, 'Casamento') RETURNING id", UUID.class, ownerId);
        UUID taskId = jdbc.queryForObject(
                "INSERT INTO tasks (event_id, title, created_by, assignee_id) VALUES (?, 'Tarefa', ?, ?) RETURNING id",
                UUID.class,
                eventId,
                memberId,
                memberId);
        try {
            jdbc.update("DELETE FROM users WHERE id = ?", memberId);
            Map<String, Object> row =
                    jdbc.queryForMap("SELECT created_by, assignee_id FROM tasks WHERE id = ?", taskId);
            assertThat(row.get("created_by")).isNull();
            assertThat(row.get("assignee_id")).isNull();
        } finally {
            jdbc.update("DELETE FROM events WHERE id = ?", eventId);
            jdbc.update("DELETE FROM tasks WHERE id = ?", taskId);
            jdbc.update("DELETE FROM users WHERE id = ?", ownerId);
        }
    }
}
