-- V3__modulith_event_publication.sql
-- Tabela de registro de eventos transacionais do Spring Modulith
-- (org.springframework.modulith.events.jpa.JpaEventPublication).
-- Necessária porque o Hibernate roda com ddl-auto: validate e não cria a tabela.

CREATE TABLE IF NOT EXISTS event_publication (
    id UUID NOT NULL PRIMARY KEY,
    event_type VARCHAR(255),
    listener_id VARCHAR(255) NOT NULL,
    publication_date TIMESTAMP(6) NOT NULL,
    serialized_event VARCHAR NOT NULL,
    completion_date TIMESTAMP(6)
);

CREATE INDEX IF NOT EXISTS idx_event_publication_completion
    ON event_publication (completion_date);
