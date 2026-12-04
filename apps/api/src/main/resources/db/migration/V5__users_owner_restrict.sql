-- V5__users_owner_restrict.sql
-- Exclusão de conta bloqueada pelo banco enquanto a pessoa for titular de
-- evento (ADR-008; users.md §5, regra 3): a cascata apagaria o casamento.

ALTER TABLE events
    DROP CONSTRAINT IF EXISTS events_owner_id_fkey;

ALTER TABLE events
    ADD CONSTRAINT events_owner_id_fkey
        FOREIGN KEY (owner_id) REFERENCES users(id) ON DELETE RESTRICT;
