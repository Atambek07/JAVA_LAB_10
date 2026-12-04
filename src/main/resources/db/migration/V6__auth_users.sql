-- ====================================================================
-- Лабораторная работа № 6 — миграция V6 (в методичке: V4__users.sql;
-- номер сдвинут: V4 занят book_version из ЛР 5, V5 — переименование
-- старой таблицы users в persons).
-- Учётные записи для Spring Security.
-- ====================================================================
CREATE TABLE users (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    username      VARCHAR(50)  NOT NULL UNIQUE,
    password_hash VARCHAR(100) NOT NULL,              -- только BCrypt-хеш, не пароль
    role          VARCHAR(20)  NOT NULL CHECK (role IN ('READER', 'LIBRARIAN', 'ADMIN')),
    card_number   VARCHAR(7)   UNIQUE REFERENCES readers (card_number),
    enabled       BOOLEAN      NOT NULL DEFAULT TRUE,
    -- номер билета заполняется только для READER и для READER обязателен
    CONSTRAINT users_card_only_for_reader CHECK ((role = 'READER') = (card_number IS NOT NULL))
);

-- Последовательность для автонумерации билетов при регистрации (R-00001 ...)
CREATE SEQUENCE reader_card_seq START WITH 1;
