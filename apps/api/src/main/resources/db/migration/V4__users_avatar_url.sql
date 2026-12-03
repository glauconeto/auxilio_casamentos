-- V4__users_avatar_url.sql
-- Perfil do usuário (feature users-profile): avatar como URL HTTPS (users.md §2).

ALTER TABLE users
    ADD COLUMN IF NOT EXISTS avatar_url VARCHAR(500);
