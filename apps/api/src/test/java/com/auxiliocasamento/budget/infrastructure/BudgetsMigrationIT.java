package com.auxiliocasamento.budget.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/** Schema de orçamento após as migrações (spec budget.md §2). */
@SpringBootTest
class BudgetsMigrationIT {

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @Tag("budget-core.AC-01")
    @Tag("budget-core.AV-01")
    @DisplayName("vendors, budget_categories e expenses com FKs, índices e default PENDING")
    void schemaAfterMigrations() {
        List<String> tables = jdbc.queryForList("""
                SELECT table_name FROM information_schema.tables
                WHERE table_schema = 'public' AND table_name IN ('vendors', 'budget_categories', 'expenses')
                ORDER BY table_name""", String.class);
        assertThat(tables).containsExactly("budget_categories", "expenses", "vendors");

        List<Map<String, Object>> fks = jdbc.queryForList("""
                SELECT conrelid::regclass::text AS source, confrelid::regclass::text AS target,
                       confdeltype::text AS on_delete
                FROM pg_constraint
                WHERE contype = 'f'
                  AND conrelid IN ('public.vendors'::regclass, 'public.budget_categories'::regclass, 'public.expenses'::regclass)
                ORDER BY 1, 2""");
        assertThat(fks)
                .contains(
                        Map.of("source", "vendors", "target", "events", "on_delete", "c"),
                        Map.of("source", "budget_categories", "target", "events", "on_delete", "c"),
                        Map.of("source", "expenses", "target", "events", "on_delete", "c"),
                        Map.of("source", "expenses", "target", "budget_categories", "on_delete", "a"),
                        Map.of("source", "expenses", "target", "vendors", "on_delete", "n"));

        String statusDefault = jdbc.queryForObject("""
                SELECT column_default FROM information_schema.columns
                WHERE table_schema = 'public' AND table_name = 'expenses' AND column_name = 'status'""", String.class);
        assertThat(statusDefault).contains("PENDING");

        for (String index : List.of(
                "idx_vendors_event",
                "idx_budget_categories_event",
                "idx_expenses_event",
                "idx_expenses_category",
                "idx_expenses_vendor",
                "idx_expenses_due_date")) {
            assertThat(jdbc.queryForObject(
                            "SELECT count(*) FROM pg_indexes WHERE schemaname = 'public' AND indexname = ?",
                            Integer.class,
                            index))
                    .isEqualTo(1);
        }
    }
}
