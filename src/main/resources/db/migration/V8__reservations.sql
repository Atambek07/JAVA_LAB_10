-- ====================================================================
-- Лабораторная работа № 10, задание 1: бронирование книг.
-- Брони образуют очередь по времени создания (created_at, затем id).
-- WAITING — в очереди; HELD — экземпляр закреплён за читателем до held_until;
-- FULFILLED — книга выдана; CANCELLED — отменена читателем; EXPIRED — закрепление истекло.
-- ====================================================================
CREATE TABLE reservations (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    book_isbn   VARCHAR(13) NOT NULL REFERENCES books (isbn) ON DELETE CASCADE,
    card_number VARCHAR(7)  NOT NULL REFERENCES readers (card_number),
    created_at  TIMESTAMPTZ NOT NULL,
    status      VARCHAR(16) NOT NULL
        CHECK (status IN ('WAITING', 'HELD', 'FULFILLED', 'CANCELLED', 'EXPIRED')),
    held_until  DATE,
    -- закреплённая бронь обязана иметь срок закрепления
    CHECK (status <> 'HELD' OR held_until IS NOT NULL)
);

-- Не более одной активной брони читателя на одну книгу (правило дублируется в сервисе:
-- там понятное сообщение 409, здесь — защита от гонки двух одновременных запросов)
CREATE UNIQUE INDEX ux_reservations_active_reader_book
    ON reservations (book_isbn, card_number) WHERE status IN ('WAITING', 'HELD');

-- Очередь книги и активные брони читателя
CREATE INDEX idx_reservations_queue ON reservations (book_isbn, status, created_at, id);
CREATE INDEX idx_reservations_reader ON reservations (card_number, status);
CREATE INDEX idx_reservations_held_until ON reservations (held_until) WHERE status = 'HELD';
