-- ====================================================================
-- Лабораторная работа № 6 — доп. задание: токены обновления.
-- Хранится только SHA-256-хеш (64 hex-символа), сам токен — у клиента.
-- ====================================================================
CREATE TABLE refresh_tokens (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id    BIGINT      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    expires_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_refresh_tokens_user_id ON refresh_tokens (user_id);
