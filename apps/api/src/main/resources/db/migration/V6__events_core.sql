-- V6__events_core.sql
-- Criação e gestão do evento (feature events-core; events.md §2): descrição
-- do evento e membros com papel. owner_id segue em RESTRICT (V5, ADR-008).

ALTER TABLE events
    ADD COLUMN IF NOT EXISTS description TEXT;

CREATE TABLE IF NOT EXISTS event_members (
    id          UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    event_id    UUID NOT NULL REFERENCES events(id) ON DELETE CASCADE,
    user_id     UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    role        VARCHAR(50) NOT NULL,   -- OWNER | ASSESSOR | COLLABORATOR | VENDOR
    invited_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (event_id, user_id)
);

CREATE INDEX IF NOT EXISTS idx_event_members_event ON event_members(event_id);
CREATE INDEX IF NOT EXISTS idx_event_members_user ON event_members(user_id);

-- O titular é sempre membro OWNER do evento (events.md §5, regra 8).
INSERT INTO event_members (event_id, user_id, role)
SELECT id, owner_id, 'OWNER' FROM events
ON CONFLICT (event_id, user_id) DO NOTHING;
