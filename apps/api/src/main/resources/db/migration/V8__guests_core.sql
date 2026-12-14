-- V8__guests_core.sql
-- Núcleo de convidados (feature guests-core; guests.md §2): grupos, convidados
-- e respostas de RSVP. As colunas de token e status já nascem aqui para a
-- fatia de convite/RSVP não precisar alterar a tabela de convidados.

CREATE TABLE IF NOT EXISTS guest_groups (
    id          UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    event_id    UUID NOT NULL REFERENCES events(id) ON DELETE CASCADE,
    name        VARCHAR(100) NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS guests (
    id                    UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    event_id              UUID NOT NULL REFERENCES events(id) ON DELETE CASCADE,
    group_id              UUID REFERENCES guest_groups(id) ON DELETE SET NULL,
    name                  VARCHAR(255) NOT NULL,
    email                 VARCHAR(255),
    phone                 VARCHAR(30),
    companions_allowed    INT NOT NULL DEFAULT 0,
    dietary_restrictions  TEXT,
    notes                 TEXT,
    invite_status         VARCHAR(30) NOT NULL DEFAULT 'PENDING',
    rsvp_token            VARCHAR(64) UNIQUE,
    rsvp_token_expires_at TIMESTAMPTZ,
    created_at            TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at            TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS guest_rsvps (
    id               UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    guest_id         UUID NOT NULL REFERENCES guests(id) ON DELETE CASCADE,
    attending        BOOLEAN NOT NULL,
    companions_count INT NOT NULL DEFAULT 0,
    notes            TEXT,
    responded_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (guest_id)
);

CREATE INDEX IF NOT EXISTS idx_guests_event ON guests(event_id);
CREATE INDEX IF NOT EXISTS idx_guests_group ON guests(group_id);
CREATE INDEX IF NOT EXISTS idx_guests_rsvp_token ON guests(rsvp_token);
CREATE INDEX IF NOT EXISTS idx_guest_rsvps_guest ON guest_rsvps(guest_id);
