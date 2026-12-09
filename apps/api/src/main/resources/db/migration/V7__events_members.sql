-- V7__events_members.sql
-- Casal como membros do evento (feature events-members; events.md §2 e §5;
-- ADR-010): papel único OWNER, entrada registrada em joined_at e convite por
-- link com token guardado como hash.

-- Participações com papéis que deixaram de existir (só havia em dados de teste).
DELETE FROM event_members WHERE role <> 'OWNER';

ALTER TABLE event_members
    ADD CONSTRAINT event_members_role_check CHECK (role = 'OWNER');

ALTER TABLE event_members
    RENAME COLUMN invited_at TO joined_at;

CREATE TABLE IF NOT EXISTS event_invites (
    id          UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    event_id    UUID NOT NULL UNIQUE REFERENCES events(id) ON DELETE CASCADE,
    token_hash  VARCHAR(64) NOT NULL UNIQUE,
    created_by  UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    expires_at  TIMESTAMPTZ NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);
