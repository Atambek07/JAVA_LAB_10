-- ====================================================================
-- Лабораторная работа № 10, задание 2: штрафы за просрочку.
-- Начисляется при возврате с просрочкой: ставка категории × дни просрочки.
-- Деньги — numeric(10,2) (в Java BigDecimal). Книга и название сохраняются
-- копией: штраф остаётся, даже если книгу потом удалят из каталога.
-- ====================================================================
CREATE TABLE fines (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    loan_id      BIGINT UNIQUE REFERENCES loans (id) ON DELETE SET NULL,
    card_number  VARCHAR(7)    NOT NULL REFERENCES readers (card_number),
    book_isbn    VARCHAR(13)   NOT NULL,
    book_title   VARCHAR(255)  NOT NULL,
    days_overdue INT           NOT NULL CHECK (days_overdue > 0),
    amount       NUMERIC(10,2) NOT NULL CHECK (amount > 0),
    accrued_on   DATE          NOT NULL,
    paid_on      DATE,
    CHECK (paid_on IS NULL OR paid_on >= accrued_on)
);

-- шестое правило выдачи: есть ли у читателя неоплаченные штрафы
CREATE INDEX idx_fines_unpaid ON fines (card_number) WHERE paid_on IS NULL;
-- отчёт по месяцам
CREATE INDEX idx_fines_accrued_on ON fines (accrued_on);
CREATE INDEX idx_fines_paid_on ON fines (paid_on) WHERE paid_on IS NOT NULL;
